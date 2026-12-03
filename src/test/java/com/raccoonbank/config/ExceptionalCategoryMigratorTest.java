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

class ExceptionalCategoryMigratorTest {

    @TempDir
    Path tempDir;

    private final ExceptionalCategoryMigrator migrator = new ExceptionalCategoryMigrator();

    @Test
    void appendsTheReservedCategoryToAnExistingLedger() throws IOException {
        String content = "Id,GroupId,SubId,GroupName,Name,Color\n"
                + "100,1,0,Fees,Fees,#8A0000\n";
        Files.writeString(tempDir.resolve("categories.csv"), content, StandardCharsets.UTF_8);

        assertTrue(migrator.migrate(tempDir));

        assertEquals(List.of(
                "Id,GroupId,SubId,GroupName,Name,Color",
                "100,1,0,Fees,Fees,#8A0000",
                "8888,88,88,Exceptional expanse,Exceptional expanse,#B9422C"),
                Files.readAllLines(tempDir.resolve("categories.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void leavesTheFileUntouchedWhenTheCategoryIsAlreadyThere() throws IOException {
        String content = "Id,GroupId,SubId,GroupName,Name,Color\n"
                + "8888,88,88,Exceptional expanse,Exceptional expanse,#B9422C\n";
        Files.writeString(tempDir.resolve("categories.csv"), content, StandardCharsets.UTF_8);

        assertFalse(migrator.migrate(tempDir));
        assertEquals(content, Files.readString(
                tempDir.resolve("categories.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void doesNotCreateADuplicateWhenTheNameIsAlreadyUsed() throws IOException {
        String content = "Id,GroupId,SubId,GroupName,Name,Color\n"
                + "990,99,0,Exceptional expanse,Exceptional expanse,#B9422C\n";
        Files.writeString(tempDir.resolve("categories.csv"), content, StandardCharsets.UTF_8);

        assertFalse(migrator.migrate(tempDir));
        assertEquals(content, Files.readString(
                tempDir.resolve("categories.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void doesNothingWhenTheFileDoesNotExist() throws IOException {
        assertFalse(migrator.migrate(tempDir));
    }
}
