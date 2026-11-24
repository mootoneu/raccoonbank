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
 * Adds a stable {@code Id} column to recurring-cost files written before rows
 * were keyed by id. The old format is {@code Day,Title,Amount,Category_Id};
 * ids are assigned sequentially in file order. Files already carrying an id
 * are left untouched.
 */
@Component
public class ReccuringCostsIdMigrator {

    static final List<String> LEGACY_HEADER = List.of("Day", "Title", "Amount", "Category_Id");
    static final List<String> CURRENT_HEADER = List.of("Id", "Day", "Title", "Amount", "Category_Id");

    private static final Logger log = LoggerFactory.getLogger(ReccuringCostsIdMigrator.class);

    public boolean migrate(Path dataDirectory) throws IOException {
        Path file = dataDirectory.resolve("reccuringcosts.csv");
        if (!Files.isRegularFile(file)) {
            return false;
        }
        List<List<String>> rows = CsvFiles.read(file);
        if (rows.isEmpty() || !CsvFiles.headerMatches(rows.get(0), LEGACY_HEADER)) {
            return false;
        }

        List<List<String>> migrated = new ArrayList<>(rows.size());
        migrated.add(CURRENT_HEADER);
        long nextId = 1;
        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (CsvFiles.isBlankRow(row)) {
                continue;
            }
            List<String> copy = new ArrayList<>(CsvFiles.padTo(row, LEGACY_HEADER.size()));
            copy.add(0, Long.toString(nextId++));
            migrated.add(copy);
        }

        CsvFiles.writeAtomically(file, migrated);
        log.info("Added Id column to reccuringcosts.csv ({} rows)", nextId - 1);
        return true;
    }
}
