package com.raccoonbank;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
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

/** Exercises the 7-argument production update path through the real HTTP API. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.ssl.enabled=false",
                "server.servlet.session.cookie.secure=false"
        })
class TransactionEditIntegrationTest {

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
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        baseUrl = "http://localhost:" + environment.getProperty("local.server.port");
    }

    @AfterAll
    static void cleanUp() throws Exception {
        try (Stream<Path> paths = Files.walk(DATA_DIR)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    @Test
    void editsEveryEditableFieldIncludingTheCategory() throws Exception {
        String title = "EDIT-TEST-" + UUID.randomUUID();
        HttpResponse<String> save = send("POST", "/api/transactions",
                "[{\"categoryId\":10,\"paymentType\":\"DEBIT\",\"amount\":-12.50,"
                        + "\"bankDate\":\"2026-11-03\",\"realDate\":\"2026-11-03\","
                        + "\"title\":\"" + title + "\",\"description\":\"old\",\"billId\":\"B1\"}]");
        assertEquals(200, save.statusCode(), save.body());

        JsonNode saved = byTitle(json(send("GET", "/api/transactions", null)), title);
        long id = saved.get("id").asLong();

        String renamed = title + "-NEW";
        HttpResponse<String> response = send("PUT", "/api/transactions/" + id,
                "{\"categoryId\":20,\"title\":\"" + renamed + "\","
                        + "\"description\":\"new note\",\"billId\":\"B2\","
                        + "\"amount\":-10.00,\"split\":null}");
        assertEquals(200, response.statusCode(), response.body());
        JsonNode updated = json(response);
        assertEquals(20, updated.get("categoryId").asLong());
        assertEquals(renamed, updated.get("title").asText());

        JsonNode reloaded = byTitle(json(send("GET", "/api/transactions", null)), renamed);
        assertEquals(20, reloaded.get("categoryId").asLong());
        assertEquals("new note", reloaded.get("description").asText());
        assertEquals("B2", reloaded.get("billId").asText());
        assertEquals(0, reloaded.get("amount").decimalValue()
                .compareTo(new java.math.BigDecimal("-10.00")));
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(10));
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode byTitle(JsonNode transactions, String title) {
        for (JsonNode node : transactions) {
            if (title.equals(node.get("title").asText())) {
                return node;
            }
        }
        throw new AssertionError("Transaction not found: " + title);
    }

    private JsonNode json(HttpResponse<String> response) {
        try {
            return objectMapper.readTree(response.body());
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid JSON: " + response.body(), ex);
        }
    }

    private static Path createTempDirectory() {
        try {
            return Files.createTempDirectory("raccoonbank-edit-test-");
        } catch (Exception ex) {
            throw new IllegalStateException("Could not create test data directory", ex);
        }
    }
}
