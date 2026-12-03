package com.raccoonbank.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.raccoonbank.csv.CsvFiles;
import com.raccoonbank.domain.Category;

/**
 * Adds the reserved "Exceptional expanse" category to ledgers created before
 * that category existed. The row is appended as-is; files that already use the
 * reserved id (or already have a category with that name) are left untouched.
 */
@Component
public class ExceptionalCategoryMigrator {

    static final String FILE = "categories.csv";
    static final List<String> HEADER = List.of(
            "Id", "GroupId", "SubId", "GroupName", "Name", "Color");

    private static final Logger log = LoggerFactory.getLogger(ExceptionalCategoryMigrator.class);

    /**
     * @return true when the category was appended to an existing file
     */
    public boolean migrate(Path dataDirectory) throws IOException {
        Path file = dataDirectory.resolve(FILE);
        if (!Files.isRegularFile(file)) {
            return false;
        }

        List<List<String>> rows = CsvFiles.read(file);
        if (rows.isEmpty() || !CsvFiles.headerMatches(rows.get(0), HEADER)) {
            log.warn("Unexpected header in {}, cannot add the exceptional category", file);
            return false;
        }

        boolean hasId = false;
        boolean hasName = false;
        for (List<String> row : rows.subList(1, rows.size())) {
            if (CsvFiles.isBlankRow(row)) {
                continue;
            }
            hasId |= parseId(row) == Category.EXCEPTIONAL_EXPANSE_ID;
            hasName |= row.size() > 4
                    && Category.EXCEPTIONAL_EXPANSE_NAME.equalsIgnoreCase(row.get(4).trim());
        }
        if (hasId) {
            return false;
        }
        if (hasName) {
            log.warn("A category named {} already exists with another id in {}; leaving it alone",
                    Category.EXCEPTIONAL_EXPANSE_NAME, file);
            return false;
        }

        Category special = Category.exceptionalExpanse();
        rows.add(List.of(
                Long.toString(special.id()),
                Long.toString(special.groupId()),
                Long.toString(special.subId()),
                special.groupName(),
                special.name(),
                special.color()));
        CsvFiles.writeAtomically(file, rows);
        log.info("Added the reserved {} category (id {}) to {}",
                Category.EXCEPTIONAL_EXPANSE_NAME, special.id(), FILE);
        return true;
    }

    private static long parseId(List<String> row) {
        try {
            return Long.parseLong(row.get(0).trim());
        } catch (RuntimeException ex) {
            return -1L;
        }
    }
}
