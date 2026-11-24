package com.raccoonbank.config;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.raccoonbank.csv.CsvUtils;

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

        List<List<String>> rows;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            rows = CsvUtils.parse(reader);
        }
        if (rows.isEmpty() || !matchesLegacyHeader(rows.get(0))) {
            return changed;
        }

        List<String> header = new ArrayList<>(rows.get(0));
        header.add(NEW_COLUMN);
        List<List<String>> migrated = new ArrayList<>(rows.size());
        migrated.add(header);
        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (isBlank(row)) {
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

        writeAtomically(file, migrated);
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

    private static boolean matchesLegacyHeader(List<String> actual) {
        if (actual.size() != LEGACY_HEADER.size()) {
            return false;
        }
        for (int index = 0; index < LEGACY_HEADER.size(); index++) {
            String value = actual.get(index);
            if (value == null || !LEGACY_HEADER.get(index).equalsIgnoreCase(value.trim())) {
                return false;
            }
        }
        return true;
    }

    private static boolean isBlank(List<String> row) {
        for (String value : row) {
            if (value != null && !value.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static void writeAtomically(Path file, List<List<String>> rows) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), file.getFileName() + "-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                for (List<String> row : rows) {
                    CsvUtils.writeRow(writer, row);
                }
            }
            try {
                Files.move(temp, file,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            Files.deleteIfExists(temp);
            throw ex;
        }
    }
}
