package com.raccoonbank.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlannedSpendingMigratorTest {

    @TempDir
    Path tempDir;

    private final PlannedSpendingMigrator migrator = new PlannedSpendingMigrator();

    @Test
    void renamesTheMisspelledFile() throws IOException {
        String content = "DueDate,Title,Amount,Category_Id,IsSpent\n"
                + "2026-11-27,Lego sets,79.97,490,false\n";
        Files.writeString(tempDir.resolve("panned_spending.csv"), content, StandardCharsets.UTF_8);

        assertTrue(migrator.migrate(tempDir));

        assertFalse(Files.exists(tempDir.resolve("panned_spending.csv")));
        assertEquals(List.of(
                "Id,DueDate,Title,Amount,Category_Id,IsSpent",
                "1,2026-11-27,Lego sets,79.97,490,false"),
                Files.readAllLines(tempDir.resolve("planned_spending.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void addsIsSpentAndIdColumnsWithDefaults() throws IOException {
        Files.writeString(tempDir.resolve("planned_spending.csv"),
                "DueDate,Title,Amount,Category_Id\n"
                        + "2026-11-27,Lego sets,79.97,490\n"
                        + ",Floki vaccin,300,\n",
                StandardCharsets.UTF_8);

        assertTrue(migrator.migrate(tempDir));

        assertEquals(List.of(
                "Id,DueDate,Title,Amount,Category_Id,IsSpent",
                "1,2026-11-27,Lego sets,79.97,490,false",
                "2,,Floki vaccin,300,,false"),
                Files.readAllLines(tempDir.resolve("planned_spending.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void addsIdToAFileThatAlreadyHasIsSpent() throws IOException {
        Files.writeString(tempDir.resolve("planned_spending.csv"),
                "DueDate,Title,Amount,Category_Id,IsSpent\n"
                        + "2026-11-27,Lego sets,79.97,490,true\n",
                StandardCharsets.UTF_8);

        assertTrue(migrator.migrate(tempDir));

        assertEquals(List.of(
                "Id,DueDate,Title,Amount,Category_Id,IsSpent",
                "1,2026-11-27,Lego sets,79.97,490,true"),
                Files.readAllLines(tempDir.resolve("planned_spending.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void leavesCurrentFormatAlone() throws IOException {
        String content = "Id,DueDate,Title,Amount,Category_Id,IsSpent\n"
                + "1,2026-11-27,Lego sets,79.97,490,true\n";
        Files.writeString(tempDir.resolve("planned_spending.csv"), content, StandardCharsets.UTF_8);

        assertFalse(migrator.migrate(tempDir));
        assertEquals(content, Files.readString(
                tempDir.resolve("planned_spending.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void doesNothingWhenTheFileDoesNotExist() throws IOException {
        assertFalse(migrator.migrate(tempDir));
    }
}
