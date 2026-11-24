package com.raccoonbank.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.raccoonbank.domain.Category;
import com.raccoonbank.domain.PlannedSpending;
import com.raccoonbank.repository.CategoryRepository;
import com.raccoonbank.repository.PlannedSpendingRepository;
import com.raccoonbank.util.Text;

/**
 * Keeps the planned spending list in due-date order. Rows are identified by a
 * stable id; the position of a row in the CSV file is kept separately so edits
 * and deletions always target the right record. The displayed index is only a
 * presentation detail returned to the frontend.
 */
@Service
public class PlannedSpendingService {

    private static final Comparator<PlannedSpending> ORDER =
            Comparator.comparing(PlannedSpending::dueDate,
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(PlannedSpending::title,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                    .thenComparing(PlannedSpending::amount,
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(PlannedSpending::categoryId,
                            Comparator.nullsLast(Comparator.naturalOrder()));

    private final PlannedSpendingRepository repository;
    private final CategoryRepository categoryRepository;
    private final LedgerLock ledgerLock;

    public PlannedSpendingService(
            PlannedSpendingRepository repository,
            CategoryRepository categoryRepository,
            LedgerLock ledgerLock) {
        this.repository = repository;
        this.categoryRepository = categoryRepository;
        this.ledgerLock = ledgerLock;
    }

    /** A planned spending with its position in the displayed order and in the file. */
    public record Entry(int index, PlannedSpending spending, int rowIndex) {
    }

    public List<Entry> findAll() {
        return entries();
    }

    public Entry create(
            LocalDate dueDate, String title, BigDecimal amount, Long categoryId, boolean isSpent) {
        return ledgerLock.call(() -> createLocked(dueDate, title, amount, categoryId, isSpent));
    }

    private Entry createLocked(
            LocalDate dueDate, String title, BigDecimal amount, Long categoryId, boolean isSpent) {
        PlannedSpending draft = validate(dueDate, title, amount, categoryId, isSpent);
        List<PlannedSpending> all = repository.findAll();
        long nextId = all.stream().mapToLong(PlannedSpending::id).max().orElse(0L) + 1;
        PlannedSpending created = new PlannedSpending(
                nextId, draft.dueDate(), draft.title(), draft.amount(),
                draft.categoryId(), draft.isSpent());
        repository.appendAll(List.of(created));
        // Build the entry from the rows we already read; no second findAll can
        // observe a different list because the whole method holds LedgerLock.
        List<PlannedSpending> withCreated = new ArrayList<>(all);
        withCreated.add(created);
        return entries(withCreated).stream()
                .filter(entry -> entry.spending().id() == created.id())
                .findFirst()
                .orElseThrow();
    }

    public Entry update(
            long id, LocalDate dueDate, String title, BigDecimal amount, Long categoryId,
            boolean isSpent) {
        return ledgerLock.call(() -> updateLocked(id, dueDate, title, amount, categoryId, isSpent));
    }

    private Entry updateLocked(
            long id, LocalDate dueDate, String title, BigDecimal amount, Long categoryId,
            boolean isSpent) {
        Entry current = entryById(id);
        PlannedSpending draft = validate(dueDate, title, amount, categoryId, isSpent);

        Map<String, String> values = new LinkedHashMap<>();
        values.put("DueDate", draft.dueDate() == null ? "" : draft.dueDate().toString());
        values.put("Title", draft.title());
        values.put("Amount", draft.amount().toPlainString());
        values.put("Category_Id", draft.categoryId() == null ? "" : Long.toString(draft.categoryId()));
        values.put("IsSpent", Boolean.toString(draft.isSpent()));
        if (!repository.updateRowAt(current.rowIndex(), values)) {
            throw new IllegalArgumentException("Unknown planned spending (id " + id + ").");
        }
        return entryForRow(current.rowIndex());
    }

    public void delete(long id) {
        ledgerLock.run(() -> deleteLocked(id));
    }

    private void deleteLocked(long id) {
        Entry current = entryById(id);
        if (!repository.deleteRowAt(current.rowIndex())) {
            throw new IllegalArgumentException("Unknown planned spending (id " + id + ").");
        }
    }

    private Entry entryById(long id) {
        return entries().stream()
                .filter(entry -> entry.spending().id() == id)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown planned spending (id " + id + ")."));
    }

    private Entry entryForRow(int rowIndex) {
        return entries().stream()
                .filter(entry -> entry.rowIndex() == rowIndex)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown planned spending (row " + rowIndex + ")."));
    }

    private List<Entry> entries() {
        return entries(repository.findAll());
    }

    private static List<Entry> entries(List<PlannedSpending> all) {
        List<Entry> sorted = new ArrayList<>(all.size());
        for (int i = 0; i < all.size(); i++) {
            sorted.add(new Entry(0, all.get(i), i));
        }
        sorted.sort((first, second) -> ORDER.compare(first.spending(), second.spending()));
        List<Entry> entries = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            Entry entry = sorted.get(i);
            entries.add(new Entry(i, entry.spending(), entry.rowIndex()));
        }
        return entries;
    }

    private PlannedSpending validate(
            LocalDate dueDate, String title, BigDecimal amount, Long categoryId, boolean isSpent) {
        String label = normalizeTitle(title);
        if (amount == null) {
            throw new IllegalArgumentException("An expected amount is required.");
        }
        return new PlannedSpending(0L, dueDate, label, amount, requireCategory(categoryId), isSpent);
    }

    private Long requireCategory(Long categoryId) {
        if (categoryId == null || categoryId <= 0) {
            return null;
        }
        boolean known = categoryRepository.findAll().stream()
                .map(Category::id)
                .anyMatch(candidate -> candidate.equals(categoryId));
        if (!known) {
            throw new IllegalArgumentException("Unknown category (id " + categoryId + ").");
        }
        return categoryId;
    }

    private static String normalizeTitle(String value) {
        String title = Text.collapseSpaces(value);
        if (title.isEmpty()) {
            throw new IllegalArgumentException("A title is required.");
        }
        return title;
    }
}
