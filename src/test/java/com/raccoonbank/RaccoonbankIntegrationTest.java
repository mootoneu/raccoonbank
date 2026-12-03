package com.raccoonbank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.ssl.enabled=false",
                "server.servlet.session.cookie.secure=false"
        })
class RaccoonbankIntegrationTest {

    private static final Path DATA_DIR = createTempDirectory();

    @DynamicPropertySource
    static void dataDirectory(DynamicPropertyRegistry registry) {
        registry.add("raccoonbank.data-directory", DATA_DIR::toString);
    }

    @Autowired
    private Environment environment;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpClient client;
    private String baseUrl;

    @BeforeEach
    void setUp() {
        client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        baseUrl = "http://localhost:" + environment.getProperty("local.server.port");
    }

    @AfterAll
    static void cleanUp() throws IOException {
        if (!Files.exists(DATA_DIR)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(DATA_DIR)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    @Test
    void servesTheFrontendAndItsVendoredLibraries() throws Exception {
        HttpResponse<String> home = get("/");
        assertEquals(200, home.statusCode());
        assertTrue(home.body().contains("RaccoonBank"));
        assertTrue(home.body().contains("/js/app.js"));
        assertTrue(home.body().contains("/vendor/jquery-3.7.1.min.js"));
        assertTrue(home.body().contains("/vendor/d3-7.9.0.min.js"));
        assertTrue(home.body().contains("id=\"spending-view\""));
        assertTrue(home.body().contains("data-range=\"month\""));
        assertTrue(home.body().contains("id=\"spending-histogram\""));
        assertTrue(home.body().contains("id=\"cashflow-chart\""));
        assertTrue(home.body().contains("id=\"cashflow-range\""));
        assertTrue(home.body().contains("data-months=\"24\""));

        assertEquals(200, get("/css/app.css").statusCode());
        assertEquals(200, get("/js/app.js").statusCode());
        HttpResponse<String> d3 = get("/vendor/d3-7.9.0.min.js");
        assertEquals(200, d3.statusCode());
        assertTrue(d3.body().length() > 100_000);
    }

    @Test
    void importsReviewsAndSavesTransactionsThroughTheRestApi() throws Exception {
        JsonNode categories = json(get("/api/categories"));
        assertTrue(categories.size() >= 11);
        assertEquals("Groceries", byName(categories, "Groceries").get("name").asText());
        assertEquals("#2E7D32", byName(categories, "Groceries").get("color").asText());
        assertEquals(10, byName(categories, "Groceries").get("id").asLong());
        assertEquals(0, byName(categories, "Groceries").get("groupId").asLong());
        assertEquals(10, byName(categories, "Groceries").get("subId").asLong());

        JsonNode other = byName(categories, "Other");
        assertEquals(110, other.get("id").asLong());
        assertEquals(1, other.get("groupId").asLong());
        assertEquals(10, other.get("subId").asLong());
        assertEquals("Bank fees", other.get("groupName").asText());

        JsonNode defaults = json(get("/api/default-categories"));
        assertTrue(defaults.size() >= 1);

        String boundary = "----RaccoonBank" + UUID.randomUUID();
        HttpRequest importRequest = HttpRequest.newBuilder(URI.create(baseUrl + "/api/transactions/import"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(
                        multipartBody(boundary, "sample.ofx", resource("/ofx/sample.ofx"))))
                .build();
        HttpResponse<String> importResponse = client.send(importRequest, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, importResponse.statusCode(), importResponse.body());

        JsonNode preview = json(importResponse);
        assertEquals("sample.ofx", preview.get("fileName").asText());
        JsonNode transactions = preview.get("transactions");
        assertEquals(5, transactions.size());

        JsonNode carrefour = byTitle(transactions, "CARREFOUR MARKET");
        assertEquals(10, carrefour.get("categoryId").asLong());
        assertEquals("DEBIT", carrefour.get("paymentType").asText());
        assertEquals("-42.15", carrefour.get("amount").decimalValue().toPlainString());
        assertEquals("2026-10-13", carrefour.get("bankDate").asText());
        assertEquals("2026-10-12", carrefour.get("realDate").asText());
        assertTrue(carrefour.get("billId").isTextual());
        assertEquals("", carrefour.get("billId").asText());
        carrefour = ((tools.jackson.databind.node.ObjectNode) carrefour)
                .put("billId", "INV-42");

        JsonNode salary = byTitle(transactions, "SALAIRE OCTOBRE");
        assertEquals(90, salary.get("categoryId").asLong());

        JsonNode transfer = byTitle(transactions, "VIREMENT PONT");
        assertEquals(0, transfer.get("categoryId").asLong());

        HttpRequest saveRequest = HttpRequest.newBuilder(URI.create(baseUrl + "/api/transactions"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(transactions.toString(), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> saveResponse = client.send(saveRequest, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, saveResponse.statusCode(), saveResponse.body());
        assertEquals(5, json(saveResponse).get("saved").asInt());

        JsonNode saved = json(get("/api/transactions"));
        assertEquals(5, saved.size());
        assertEquals("VIREMENT PONT", saved.get(0).get("title").asText(),
                "transactions are returned newest first");
        assertEquals("INV-42", byTitle(saved, "CARREFOUR MARKET").get("billId").asText());
        assertTrue(byTitle(saved, "SALAIRE OCTOBRE").get("billId").isTextual());

        List<String> lines = Files.readAllLines(DATA_DIR.resolve("transactions.csv"), StandardCharsets.UTF_8);
        assertEquals(6, lines.size());
        assertEquals("Id,Category_Id,PaymentType,Amount,BankDate,RealDate,Title,Description,Bill_Id",
                lines.get(0));
        assertTrue(lines.get(1).startsWith(
                "1,10,DEBIT,-42.15,2026-10-13,2026-10-12,CARREFOUR MARKET,,INV-42"));
    }

    @Test
    void createsDefaultCategoryRulesFromAReviewedLine() throws Exception {
        String body = """
                {"categoryId":20,"pattern":"  TEST   RULE MERCHANT ","description":"  Lunch   out  "}
                """;

        HttpResponse<String> response = postJson("/api/default-categories", body);
        assertEquals(201, response.statusCode(), response.body());

        JsonNode created = json(response);
        assertTrue(created.get("id").asLong() > 0);
        assertEquals(20, created.get("categoryId").asLong());
        assertEquals("TEST RULE MERCHANT", created.get("pattern").asText());
        assertEquals("Lunch out", created.get("description").asText());

        boolean listed = false;
        for (JsonNode rule : json(get("/api/default-categories"))) {
            if ("TEST RULE MERCHANT".equals(rule.get("pattern").asText())) {
                listed = true;
                assertEquals(20, rule.get("categoryId").asLong());
                assertEquals("Lunch out", rule.get("description").asText());
            }
        }
        assertTrue(listed, "the new rule must be listed");

        HttpResponse<String> duplicate = postJson("/api/default-categories", body);
        assertEquals(409, duplicate.statusCode());
        assertTrue(json(duplicate).get("detail").asText().contains("already exists"));

        HttpResponse<String> uncategorized = postJson("/api/default-categories",
                "{\"categoryId\":0,\"pattern\":\"NO CATEGORY\",\"description\":\"\"}");
        assertEquals(400, uncategorized.statusCode());
    }

    @Test
    void managesRecurringCostsThroughTheRestApi() throws Exception {
        String title = "TEST-RECURRING-" + UUID.randomUUID();

        HttpResponse<String> create = postJson("/api/reccuring-costs",
                "{\"day\":12,\"title\":\"" + title + "\",\"amount\":-99.50,\"categoryId\":10}");
        assertEquals(201, create.statusCode(), create.body());
        JsonNode created = json(create);
        assertEquals(12, created.get("day").asInt());
        assertEquals(title, created.get("title").asText());
        assertEquals(0, created.get("amount").decimalValue()
                .compareTo(new java.math.BigDecimal("-99.50")));
        assertEquals(10, created.get("categoryId").asLong());

        boolean listed = false;
        for (JsonNode cost : json(get("/api/reccuring-costs"))) {
            if (title.equals(cost.get("title").asText())) {
                listed = true;
            }
        }
        assertTrue(listed, "the recurring cost must be listed");

        String renamed = title + "-RENAMED";
        String updateBody = "{\"day\":15,\"title\":\"" + renamed
                + "\",\"amount\":-100.00,\"categoryId\":10}";
        HttpResponse<String> update = sendJson("PUT",
                "/api/reccuring-costs/" + created.get("id").asLong(), updateBody);
        assertEquals(200, update.statusCode(), update.body());
        assertEquals(15, json(update).get("day").asInt());
        assertEquals(renamed, json(update).get("title").asText());

        HttpResponse<String> delete = sendJson("DELETE",
                "/api/reccuring-costs/" + created.get("id").asLong(), null);
        assertEquals(204, delete.statusCode(), delete.body());

        for (JsonNode cost : json(get("/api/reccuring-costs"))) {
            assertTrue(!renamed.equals(cost.get("title").asText()));
        }
    }

    @Test
    void managesPlannedSpendingThroughTheRestApi() throws Exception {
        String title = "TEST-PLANNED-" + UUID.randomUUID();

        HttpResponse<String> create = postJson("/api/planned-spending",
                "{\"dueDate\":\"2026-11-27\",\"title\":\"" + title
                        + "\",\"amount\":79.97,\"categoryId\":10,\"isSpent\":true}");
        assertEquals(201, create.statusCode(), create.body());
        JsonNode created = json(create);
        assertEquals("2026-11-27", created.get("dueDate").asText());
        assertEquals(title, created.get("title").asText());
        assertEquals(0, created.get("amount").decimalValue()
                .compareTo(new java.math.BigDecimal("79.97")));
        assertTrue(created.get("isSpent").asBoolean(), "the planned spending must be marked spent");

        boolean listed = false;
        for (JsonNode spending : json(get("/api/planned-spending"))) {
            if (title.equals(spending.get("title").asText())) {
                listed = true;
            }
        }
        assertTrue(listed, "the planned spending must be listed");

        String updateBody = "{\"dueDate\":\"2026-12-01\",\"title\":\"" + title
                + "-RENAMED\",\"amount\":85.00,\"categoryId\":null,\"isSpent\":false}";
        HttpResponse<String> update = sendJson("PUT",
                "/api/planned-spending/" + created.get("id").asLong(), updateBody);
        assertEquals(200, update.statusCode(), update.body());
        assertEquals("2026-12-01", json(update).get("dueDate").asText());
        assertEquals(title + "-RENAMED", json(update).get("title").asText());
        assertTrue(json(update).get("categoryId").isNull());
        assertFalse(json(update).get("isSpent").asBoolean());

        HttpResponse<String> delete = sendJson("DELETE",
                "/api/planned-spending/" + created.get("id").asLong(), null);
        assertEquals(204, delete.statusCode(), delete.body());

        for (JsonNode spending : json(get("/api/planned-spending"))) {
            assertTrue(!(title + "-RENAMED").equals(spending.get("title").asText()));
        }
    }

    @Test
    void rejectsInvalidTransactionsWithAProblemDetail() throws Exception {
        String body = """
                [{"categoryId":10,"paymentType":"DEBIT","amount":-5.00,"title":"NO DATE"}]
                """;
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/transactions"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(400, response.statusCode());
        JsonNode problem = json(response);
        assertNotNull(problem.get("detail"));
        assertTrue(problem.get("detail").asText().contains("bank date"));
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postJson(String path, String body) throws Exception {
        return sendJson("POST", path, body);
    }

    private HttpResponse<String> sendJson(String method, String path, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10));
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode json(HttpResponse<String> response) {
        return objectMapper.readTree(response.body());
    }

    private static JsonNode byName(JsonNode categories, String name) {
        for (JsonNode category : categories) {
            if (name.equals(category.get("name").asText())) {
                return category;
            }
        }
        throw new AssertionError("Category not found: " + name);
    }

    private static JsonNode byTitle(JsonNode transactions, String title) {
        for (JsonNode transaction : transactions) {
            if (title.equals(transaction.get("title").asText())) {
                return transaction;
            }
        }
        throw new AssertionError("Transaction not found: " + title);
    }

    private static byte[] resource(String path) throws IOException {
        try (InputStream input = RaccoonbankIntegrationTest.class.getResourceAsStream(path)) {
            if (input == null) {
                throw new IOException("Missing test resource " + path);
            }
            return input.readAllBytes();
        }
    }

    private static byte[] multipartBody(String boundary, String fileName, byte[] content) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write("Content-Type: application/x-ofx\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        body.write(content);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return body.toByteArray();
    }

    private static Path createTempDirectory() {
        try {
            return Files.createTempDirectory("raccoonbank-test-");
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create test data directory", ex);
        }
    }
}
