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
 * Brings planned-spending files up to the current format: the misspelled
 * {@code panned_spending.csv} name is renamed and the {@code IsSpent} column is
 * added when missing. Files already using the current name and header are left
 * untouched.
 */
@Component
public class PlannedSpendingMigrator {

    static final String LEGACY_FILE = "panned_spending.csv";
    static final String CURRENT_FILE = "planned_spending.csv";
    static final List<String> LEGACY_HEADER = List.of("DueDate", "Title", "Amount", "Category_Id");
    static final String NEW_COLUMN = "IsSpent";
    static final String DEFAULT_VALUE = "false";

    private static final Logger log = LoggerFactory.getLogger(PlannedSpendingMigrator.class);

    /**
     * @return true when a legacy file was found and rewritten
     */
    public boolean migrate(Path dataDirectory) throws IOException {
        boolean changed = renameLegacyFile(dataDirectory);

        Path file = dataDirectory.resolve(CURRENT_FILE);
        if (!Files.isRegularFile(file)) {
            return changed;
        }

        List<List<String>> rows = CsvFiles.read(file);
        if (rows.isEmpty() || !CsvFiles.headerMatches(rows.get(0), LEGACY_HEADER)) {
            return changed;
        }

        List<String> header = new ArrayList<>(rows.get(0));
        header.add(NEW_COLUMN);
        List<List<String>> migrated = new ArrayList<>(rows.size());
        migrated.add(header);
        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (CsvFiles.isBlankRow(row)) {
                continue;
            }
            List<String> copy = new ArrayList<>(row);
            while (copy.size() < LEGACY_HEADER.size()) {
                copy.add("");
            }
            if (copy.size() == LEGACY_HEADER.size()) {
                copy.add(DEFAULT_VALUE);
            }
            migrated.add(copy);
        }

        CsvFiles.writeAtomically(file, migrated);
        log.info("Added {} column to {} (default {})", NEW_COLUMN, CURRENT_FILE, DEFAULT_VALUE);
        return true;
    }

    private static boolean renameLegacyFile(Path dataDirectory) throws IOException {
        Path legacy = dataDirectory.resolve(LEGACY_FILE);
        if (!Files.isRegularFile(legacy)) {
            return false;
        }
        Path current = dataDirectory.resolve(CURRENT_FILE);
        if (Files.exists(current)) {
            log.warn("Both {} and {} exist; leaving the legacy file untouched", LEGACY_FILE, CURRENT_FILE);
            return false;
        }
        Files.move(legacy, current);
        log.info("Renamed {} to {}", LEGACY_FILE, CURRENT_FILE);
        return true;
    }

}
