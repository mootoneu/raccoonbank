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

class ReccuringCostsIdMigratorTest {

    @TempDir
    Path tempDir;

    private final ReccuringCostsIdMigrator migrator = new ReccuringCostsIdMigrator();

    @Test
    void addsStableIdsToLegacyRows() throws IOException {
        Files.writeString(tempDir.resolve("reccuringcosts.csv"),
                "Day,Title,Amount,Category_Id\n"
                        + "5,RENT,-800.00,100\n"
                        + "20,INSURANCE,-120.00,110\n",
                StandardCharsets.UTF_8);

        assertTrue(migrator.migrate(tempDir));

        assertEquals(List.of(
                "Id,Day,Title,Amount,Category_Id",
                "1,5,RENT,-800.00,100",
                "2,20,INSURANCE,-120.00,110"),
                Files.readAllLines(tempDir.resolve("reccuringcosts.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void leavesCurrentFormatAlone() throws IOException {
        String content = "Id,Day,Title,Amount,Category_Id\n1,5,RENT,-800.00,100\n";
        Files.writeString(tempDir.resolve("reccuringcosts.csv"), content, StandardCharsets.UTF_8);

        assertFalse(migrator.migrate(tempDir));
        assertEquals(content, Files.readString(tempDir.resolve("reccuringcosts.csv")));
    }

    @Test
    void doesNothingWhenTheFileDoesNotExist() throws IOException {
        assertFalse(migrator.migrate(tempDir));
    }
}
