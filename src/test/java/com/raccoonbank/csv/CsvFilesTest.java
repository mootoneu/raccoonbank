package com.raccoonbank.csv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvFilesTest {

    @TempDir
    Path tempDir;

    @Test
    void readsAndWritesRowsWithQuoting() throws Exception {
        Path file = tempDir.resolve("data.csv");
        List<List<String>> rows = List.of(
                List.of("Id", "Title"),
                List.of("1", "Hello, world"));

        CsvFiles.writeAtomically(file, rows);

        assertEquals(rows, CsvFiles.read(file));
    }

    @Test
    void headerMatchingIgnoresCaseAndWhitespace() {
        assertTrue(CsvFiles.headerMatches(
                List.of(" id ", "CATEGORY_ID"), List.of("Id", "Category_Id")));
        assertFalse(CsvFiles.headerMatches(List.of("Id"), List.of("Id", "Name")));
    }

    @Test
    void detectsBlankRowsAndPadsShortOnes() {
        assertTrue(CsvFiles.isBlankRow(Arrays.asList("", null, "  ")));
        assertFalse(CsvFiles.isBlankRow(List.of("", "x")));

        assertEquals(List.of("1", "", ""), CsvFiles.padTo(List.of("1"), 3));
    }

    @Test
    void atomicWriteLeavesNoTemporaryFile() throws Exception {
        Path file = tempDir.resolve("data.csv");
        CsvFiles.writeAtomically(file, List.of(List.of("Id"), List.of("1")));

        try (var files = Files.list(tempDir)) {
            assertEquals(List.of("data.csv"), files.map(path -> path.getFileName().toString()).toList());
        }
    }
}
