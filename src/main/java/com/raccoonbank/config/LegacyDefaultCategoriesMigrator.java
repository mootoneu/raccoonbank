package com.raccoonbank.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.raccoonbank.csv.CsvFiles;

/**
 * Adds the {@code Description} column to default category files written before
 * the field existed. The migration runs once at startup, after the rolling
 * backup has copied the original file, and is a no-op for current files.
 */
@Component
public class LegacyDefaultCategoriesMigrator {

    static final List<String> LEGACY_HEADER = List.of("Id", "Category_Id", "Pattern");
    static final List<String> CURRENT_HEADER = List.of("Id", "Category_Id", "Pattern", "Description");

    private static final Logger log = LoggerFactory.getLogger(LegacyDefaultCategoriesMigrator.class);

    /**
     * @return true when a legacy file was found and rewritten
     */
    public boolean migrate(Path dataDirectory) throws IOException {
        Path file = dataDirectory.resolve("defaultcategories.csv");
        if (!Files.isRegularFile(file)) {
            return false;
        }

        List<List<String>> rows = CsvFiles.read(file);
        if (rows.isEmpty() || !CsvFiles.headerMatches(rows.get(0), LEGACY_HEADER)) {
            return false;
        }

        List<List<String>> migrated = new ArrayList<>(rows.size());
        migrated.add(CURRENT_HEADER);
        int count = 0;
        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (CsvFiles.isBlankRow(row)) {
                continue;
            }
            migrated.add(List.of(
                    field(row, 0),
                    field(row, 1),
                    field(row, 2),
                    ""));
            count++;
        }

        CsvFiles.writeAtomically(file, migrated);
        log.info("Migrated {} default category rules in {} to the current CSV format",
                count, file);
        return true;
    }

    private static String field(List<String> row, int index) {
        return index < row.size() && row.get(index) != null ? row.get(index) : "";
    }
}
