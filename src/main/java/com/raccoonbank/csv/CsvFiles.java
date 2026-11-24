package com.raccoonbank.csv;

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

/**
 * Small file helpers shared by the startup migrations. Keeps CSV reading,
 * padding, header comparison and atomic rewriting in one place so a new
 * migration does not copy another one's private methods.
 */
public final class CsvFiles {

    private CsvFiles() {
    }

    public static List<List<String>> read(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return CsvUtils.parse(reader);
        }
    }

    /** Writes rows directly to {@code file}; use for staged temporary files. */
    public static void write(Path file, List<List<String>> rows) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            for (List<String> row : rows) {
                CsvUtils.writeRow(writer, row);
            }
        }
    }

    public static void writeAtomically(Path file, List<List<String>> rows) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), file.getFileName() + "-", ".tmp");
        try {
            write(temp, rows);
            moveAtomically(temp, file);
        } catch (IOException ex) {
            Files.deleteIfExists(temp);
            throw ex;
        }
    }

    public static void moveAtomically(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static boolean isBlankRow(List<String> row) {
        for (String value : row) {
            if (value != null && !value.isBlank()) {
                return false;
            }
        }
        return true;
    }

    /** Returns a copy padded with empty strings to exactly {@code size} columns. */
    public static List<String> padTo(List<String> row, int size) {
        List<String> padded = new ArrayList<>(size);
        for (int index = 0; index < size; index++) {
            padded.add(index < row.size() && row.get(index) != null ? row.get(index) : "");
        }
        return padded;
    }

    /** Compares headers ignoring case and surrounding whitespace. */
    public static boolean headerMatches(List<String> actual, List<String> expected) {
        if (actual.size() != expected.size()) {
            return false;
        }
        for (int index = 0; index < expected.size(); index++) {
            String value = actual.get(index);
            if (value == null || !expected.get(index).equalsIgnoreCase(value.trim())) {
                return false;
            }
        }
        return true;
    }
}
