package com.raccoonbank.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.raccoonbank.csv.CsvException;
import com.raccoonbank.csv.CsvFiles;

/**
 * Converts ledger files written by the first RaccoonBank version. Those files
 * have no Description column and store dates as {@code MM/dd/yyyy HH:mm:ss}.
 * The migration runs once at startup, after the rolling backup has copied the
 * original file, and rewrites the ledger in the current 9-column ISO format.
 */
@Component
public class LegacyTransactionsMigrator {

    static final List<String> LEGACY_HEADER = List.of(
            "Id", "Category_Id", "PaymentType", "Amount", "BankDate",
            "RealDate", "Title", "Bill_Id");
    static final List<String> CURRENT_HEADER = List.of(
            "Id", "Category_Id", "PaymentType", "Amount", "BankDate",
            "RealDate", "Title", "Description", "Bill_Id");

    private static final Logger log = LoggerFactory.getLogger(LegacyTransactionsMigrator.class);
    private static final DateTimeFormatter LEGACY_DATE_TIME =
            DateTimeFormatter.ofPattern("M/d/uuuu H:mm:ss");
    private static final DateTimeFormatter LEGACY_DATE =
            DateTimeFormatter.ofPattern("M/d/uuuu");

    /**
     * @return true when a legacy ledger was found and rewritten
     */
    public boolean migrate(Path dataDirectory) throws IOException {
        Path file = dataDirectory.resolve("transactions.csv");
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
            List<String> padded = CsvFiles.padTo(row, LEGACY_HEADER.size());
            String bankDate = isoDate(padded.get(4), index, "BankDate");
            String realDate = isoDate(padded.get(5), index, "RealDate");
            if (realDate.isEmpty()) {
                realDate = bankDate;
            }
            migrated.add(List.of(
                    padded.get(0),
                    padded.get(1),
                    padded.get(2),
                    padded.get(3),
                    bankDate,
                    realDate,
                    padded.get(6),
                    "",
                    legacyBillId(padded.get(7))));
            count++;
        }

        CsvFiles.writeAtomically(file, migrated);
        log.info("Migrated {} legacy transactions in {} to the current CSV format",
                count, file);
        return true;
    }

    /**
     * The old ledger stored bill ids as integers, where 0 meant "no bill".
     * Convert that sentinel once, during the migration; from now on 0 is a
     * perfectly valid free-form bill id.
     */
    private static String legacyBillId(String value) {
        return "0".equals(value == null ? "" : value.trim()) ? "" : value;
    }

    static String isoDate(String value, int record, String field) {
        String date = value == null ? "" : value.trim();
        if (date.isEmpty()) {
            return "";
        }
        try {
            if (date.length() >= 10 && date.charAt(4) == '-' && date.charAt(7) == '-') {
                return LocalDate.parse(date.substring(0, 10)).toString();
            }
            if (date.length() > 10) {
                return LocalDateTime.parse(date, LEGACY_DATE_TIME).toLocalDate().toString();
            }
            return LocalDate.parse(date, LEGACY_DATE).toString();
        } catch (DateTimeParseException ex) {
            throw new CsvException("transactions.csv record " + record
                    + ": invalid " + field + " date '" + value + "'");
        }
    }
}
