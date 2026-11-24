package com.raccoonbank.csv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AbstractCsvRepositoryTest {

    private static final List<String> HEADER = List.of("Id", "Category_Id", "Name");
    private static final String SEED = "Id,Category_Id,Name\n"
            + "1,10,alpha\n"
            + "2,20,beta\n"
            + "3,10,gamma\n"
            + "4,,delta\n"
            + "5,10\n";

    @TempDir
    Path tempDir;

    private TestRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        Files.writeString(tempDir.resolve("test.csv"), SEED);
        repository = new TestRepository(tempDir);
    }

    @Test
    void replaceLongValueOnlyTouchesMatchingRows() {
        assertEquals(3, repository.replaceLongValue("Category_Id", 10, 99));

        assertEquals(List.of(
                "Id,Category_Id,Name", "1,99,alpha", "2,20,beta", "3,99,gamma", "4,,delta", "5,99,"),
                lines());
    }

    @Test
    void replaceLongValueWritesNothingWhenThereIsNoMatch() throws Exception {
        String before = Files.readString(repository.file());

        assertEquals(0, repository.replaceLongValue("Category_Id", 77, 99));
        assertEquals(before, Files.readString(repository.file()));
    }

    @Test
    void updateRowAndUpdateRowsSetColumnsByNumericKey() {
        assertTrue(repository.updateRow("Id", 2, Map.of("Name", "BETA", "Category_Id", "30")));
        assertEquals(2, repository.updateRows("Id", Set.of(1L, 3L), Map.of("Name", "shared")));

        assertEquals(List.of(
                "Id,Category_Id,Name", "1,10,shared", "2,30,BETA", "3,10,shared", "4,,delta", "5,10"),
                lines());
    }

    @Test
    void updateRowsByTextIgnoresCaseAndWhitespace() throws Exception {
        Files.writeString(repository.file(), "Id,Category_Id,Name\n1,10,alpha\n2,20, Alpha \n");

        assertEquals(2, repository.updateRowsByText("Name", " alpha ", Map.of("Category_Id", "40")));

        assertEquals(List.of("Id,Category_Id,Name", "1,40,alpha", "2,40,\" Alpha \""), lines());
    }

    @Test
    void deleteRowsByTextRemovesMatchingRows() {
        assertEquals(1, repository.deleteRowsByText("Name", "GAMMA"));

        assertEquals(List.of(
                "Id,Category_Id,Name", "1,10,alpha", "2,20,beta", "4,,delta", "5,10"), lines());
    }

    @Test
    void deleteLongValueRemovesMatchingRows() {
        assertEquals(3, repository.deleteLongValue("Category_Id", 10));

        assertEquals(List.of("Id,Category_Id,Name", "2,20,beta", "4,,delta"), lines());
    }

    @Test
    void updateRowAtCountsOnlyNonBlankDataRows() throws Exception {
        Files.writeString(repository.file(),
                "Id,Category_Id,Name\n\n1,10,alpha\n\n2,20,beta\n");

        assertTrue(repository.updateRowAt(1, Map.of("Name", "changed")));

        assertEquals(List.of("Id,Category_Id,Name", "", "1,10,alpha", "", "2,20,changed"), lines());
        assertFalse(repository.updateRowAt(9, Map.of("Name", "none")));
    }

    @Test
    void deleteRowAtCountsOnlyNonBlankDataRows() throws Exception {
        Files.writeString(repository.file(),
                "Id,Category_Id,Name\n\n1,10,alpha\n\n2,20,beta\n");

        assertTrue(repository.deleteRowAt(0));

        assertEquals(List.of("Id,Category_Id,Name", "", "", "2,20,beta"), lines());
        assertFalse(repository.deleteRowAt(9));
    }

    @Test
    void rewriteAllCanUpdateAndAppendInOnePass() {
        boolean applied = repository.rewriteAll(rows -> {
            rows.get(1).set(2, "renamed");
            rows.add(List.of("6", "60", "appended"));
            return rows;
        });

        assertTrue(applied);
        assertEquals("1,10,renamed", lines().get(1));
        assertEquals("6,60,appended", lines().get(6));
    }

    @Test
    void rejectsAnUnknownColumnAndAWrongHeader() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> repository.updateRow("Id", 1, Map.of("Missing", "x")));

        Files.writeString(repository.file(), "Id,Name\n1,alpha\n");
        assertThrows(CsvException.class, () -> repository.findAll());
    }

    private List<String> lines() {
        try {
            return Files.readAllLines(repository.file());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private record Row(long id, long categoryId, String name) {
    }

    private static final class TestRepository extends AbstractCsvRepository<Row> {
        TestRepository(Path dataDirectory) {
            super(dataDirectory, "test.csv", HEADER);
        }

        @Override
        protected Row fromRow(List<String> row) {
            return new Row(requiredLong(row, 0, "Id"), optionalLong(row, 1, 0), text(row, 2));
        }

        @Override
        protected List<String> toRow(Row value) {
            return List.of(Long.toString(value.id()), Long.toString(value.categoryId()), value.name());
        }

        protected boolean rewriteAll(UnaryOperator<List<List<String>>> transform) {
            return super.rewriteAll(transform);
        }
    }
}
