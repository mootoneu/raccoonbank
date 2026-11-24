package com.raccoonbank.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.raccoonbank.domain.Category;
import com.raccoonbank.domain.ReccuringCosts;
import com.raccoonbank.repository.CategoryRepository;
import com.raccoonbank.repository.ReccuringCostsRepository;
import com.raccoonbank.util.Text;

@Service
public class ReccuringCostsService {

    private final ReccuringCostsRepository repository;
    private final CategoryRepository categoryRepository;
    private final LedgerLock ledgerLock;

    public ReccuringCostsService(
            ReccuringCostsRepository repository,
            CategoryRepository categoryRepository,
            LedgerLock ledgerLock) {
        this.repository = repository;
        this.categoryRepository = categoryRepository;
        this.ledgerLock = ledgerLock;
    }

    public List<ReccuringCosts> findAll() {
        return repository.findAll().stream()
                .sorted(Comparator
                        .comparingInt(ReccuringCosts::day)
                        .thenComparing(ReccuringCosts::title, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * Adds an expected recurring cost with a fresh, stable id. Titles are unique
     * (ignoring case) because the title links a cost to its saved transactions.
     */
    public ReccuringCosts create(int day, String title, BigDecimal amount, Long categoryId) {
        return ledgerLock.call(() -> createLocked(day, title, amount, categoryId));
    }

    private ReccuringCosts createLocked(int day, String title, BigDecimal amount, Long categoryId) {
        String label = normalizeTitle(title);
        int expectedDay = normalizeDay(day);
        BigDecimal expectedAmount = requireAmount(amount);
        long category = requireCategory(categoryId);

        List<ReccuringCosts> existing = repository.findAll();
        if (existing.stream().anyMatch(cost -> sameTitle(cost.title(), label))) {
            throw new IllegalArgumentException("A recurring cost titled \"" + label + "\" already exists.");
        }

        long nextId = existing.stream().mapToLong(ReccuringCosts::id).max().orElse(0L) + 1;
        ReccuringCosts created = new ReccuringCosts(nextId, expectedDay, label, expectedAmount, category);
        repository.appendAll(List.of(created));
        return created;
    }

    /**
     * Changes the recurring cost identified by {@code id}. The title may change;
     * the id and the transaction-matching title stay independent.
     */
    public ReccuringCosts update(
            long id, int day, String title, BigDecimal amount, Long categoryId) {
        return ledgerLock.call(() -> updateLocked(id, day, title, amount, categoryId));
    }

    private ReccuringCosts updateLocked(
            long id, int day, String title, BigDecimal amount, Long categoryId) {
        String label = normalizeTitle(title);
        int expectedDay = normalizeDay(day);
        BigDecimal expectedAmount = requireAmount(amount);
        long category = requireCategory(categoryId);

        List<ReccuringCosts> existing = repository.findAll();
        ReccuringCosts current = existing.stream()
                .filter(cost -> cost.id() == id)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown recurring cost (id " + id + ")."));
        if (!sameTitle(current.title(), label)
                && existing.stream().anyMatch(cost -> sameTitle(cost.title(), label))) {
            throw new IllegalArgumentException("A recurring cost titled \"" + label + "\" already exists.");
        }

        Map<String, String> values = new LinkedHashMap<>();
        values.put("Day", Integer.toString(expectedDay));
        values.put("Title", label);
        values.put("Amount", expectedAmount.toPlainString());
        values.put("Category_Id", Long.toString(category));
        repository.updateRows("Id", Set.of(id), values);
        return new ReccuringCosts(id, expectedDay, label, expectedAmount, category);
    }

    /**
     * Removes the recurring cost with the given id.
     */
    public void delete(long id) {
        ledgerLock.run(() -> deleteLocked(id));
    }

    private void deleteLocked(long id) {
        if (repository.deleteLongValue("Id", id) == 0) {
            throw new IllegalArgumentException("Unknown recurring cost (id " + id + ").");
        }
    }

    private long requireCategory(Long categoryId) {
        long id = categoryId == null ? 0L : categoryId;
        if (id <= 0) {
            throw new IllegalArgumentException("Choose a category for the recurring cost.");
        }
        boolean known = categoryRepository.findAll().stream()
                .map(Category::id)
                .anyMatch(candidate -> candidate == id);
        if (!known) {
            throw new IllegalArgumentException("Unknown category (id " + id + ").");
        }
        return id;
    }

    private static int normalizeDay(int day) {
        if (day < 1 || day > 31) {
            throw new IllegalArgumentException("The expected day must be between 1 and 31.");
        }
        return day;
    }

    private static BigDecimal requireAmount(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("An expected amount is required.");
        }
        return amount;
    }

    private static String normalizeTitle(String value) {
        String title = Text.collapseSpaces(value);
        if (title.isEmpty()) {
            throw new IllegalArgumentException("A title is required.");
        }
        return title;
    }

    private static boolean sameTitle(String first, String second) {
        return first != null && second != null && first.trim().equalsIgnoreCase(second.trim());
    }
}
