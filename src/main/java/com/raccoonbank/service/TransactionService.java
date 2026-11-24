package com.raccoonbank.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.raccoonbank.domain.Category;
import com.raccoonbank.domain.Transaction;
import com.raccoonbank.domain.TransactionDraft;
import com.raccoonbank.repository.CategoryRepository;
import com.raccoonbank.repository.TransactionRepository;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final LedgerLock ledgerLock;

    public TransactionService(
            TransactionRepository transactionRepository,
            CategoryRepository categoryRepository,
            LedgerLock ledgerLock) {
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
        this.ledgerLock = ledgerLock;
    }

    public List<Transaction> findAll() {
        return transactionRepository.findAll().stream()
                .sorted(Comparator
                        .comparing(Transaction::bankDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Transaction::id, Comparator.reverseOrder()))
                .toList();
    }

    /**
     * Validates and appends the drafts to transactions.csv with fresh sequential
     * identifiers. The method is synchronized so two saves cannot allocate the
     * same identifiers.
     */
    public int saveAll(List<TransactionDraft> drafts) {
        return ledgerLock.call(() -> saveAllLocked(drafts));
    }

    private int saveAllLocked(List<TransactionDraft> drafts) {
        if (drafts == null || drafts.isEmpty()) {
            return 0;
        }

        Set<Long> knownCategories = new HashSet<>();
        for (Category category : categoryRepository.findAll()) {
            knownCategories.add(category.id());
        }

        long nextId = transactionRepository.findAll().stream()
                .mapToLong(Transaction::id)
                .max()
                .orElse(0L) + 1;

        List<Transaction> transactions = new ArrayList<>(drafts.size());
        for (int i = 0; i < drafts.size(); i++) {
            TransactionDraft draft = drafts.get(i);
            String prefix = "Row " + (i + 1) + ": ";
            if (draft == null) {
                throw new IllegalArgumentException(prefix + "transaction is missing.");
            }

            long categoryId = draft.categoryId() == null ? 0L : draft.categoryId();
            if (categoryId < 0) {
                throw new IllegalArgumentException(prefix + "category is invalid.");
            }
            if (categoryId != 0 && !knownCategories.contains(categoryId)) {
                throw new IllegalArgumentException(prefix + "unknown category (id " + categoryId + ").");
            }

            BigDecimal amount = draft.amount();
            if (amount == null) {
                throw new IllegalArgumentException(prefix + "amount is required.");
            }
            if (draft.bankDate() == null) {
                throw new IllegalArgumentException(prefix + "bank date is required.");
            }

            String title = draft.title() == null ? "" : draft.title().trim();
            if (title.isEmpty()) {
                throw new IllegalArgumentException(prefix + "title is required.");
            }

            LocalDate realDate = draft.realDate() == null ? draft.bankDate() : draft.realDate();

            transactions.add(new Transaction(
                    nextId++,
                    categoryId,
                    trimToEmpty(draft.paymentType()),
                    amount,
                    draft.bankDate(),
                    realDate,
                    title,
                    trimToEmpty(draft.description()),
                    trimToEmpty(draft.billId())));
        }

        transactionRepository.appendAll(transactions);
        return transactions.size();
    }

    /**
     * Changes the category and description of a saved transaction. Every other
     * field is kept as stored.
     */
    public Transaction updateTransaction(long id, long categoryId, String description) {
        return ledgerLock.call(() -> updateTransaction(id, categoryId, description, null));
    }

    /**
     * Changes the category, description and reference (bill identifier) of a
     * saved transaction. A {@code null} reference leaves it unchanged. Every other
     * field is kept as stored.
     */
    public Transaction updateTransaction(
            long id, long categoryId, String description, String billId) {
        return ledgerLock.call(() -> updateTransactionLocked(id, categoryId, description, billId));
    }

    private Transaction updateTransactionLocked(
            long id, long categoryId, String description, String billId) {
        if (categoryId < 0) {
            throw new IllegalArgumentException("Category is invalid.");
        }
        if (categoryId != 0 && categoryRepository.findAll().stream()
                .noneMatch(category -> category.id() == categoryId)) {
            throw new IllegalArgumentException("Unknown category (id " + categoryId + ").");
        }
        Transaction existing = transactionRepository.findAll().stream()
                .filter(transaction -> transaction.id() == id)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown transaction (id " + id + ")."));

        String text = trimToEmpty(description);
        String reference = billId == null ? existing.billId() : trimToEmpty(billId);
        transactionRepository.updateRow("Id", id, Map.of(
                "Category_Id", Long.toString(categoryId),
                "Description", text,
                "Bill_Id", reference));
        return new Transaction(
                existing.id(),
                categoryId,
                existing.paymentType(),
                existing.amount(),
                existing.bankDate(),
                existing.realDate(),
                existing.title(),
                text,
                reference);
    }

    /**
     * Values for the second transaction created when a saved transaction is
     * split. Its category, payment type and dates are copied from the original.
     */
    public record SplitValues(String title, String description, String billId, BigDecimal amount) {
    }

    /**
     * Updates the editable fields of a saved transaction and, when {@code split}
     * is given, appends a second transaction copied from the original. A null
     * editable field leaves the stored value unchanged.
     */
    public Transaction updateTransaction(
            long id, long categoryId, String title, String description, String billId,
            BigDecimal amount, SplitValues split) {
        return ledgerLock.call(() -> updateTransactionLocked(
                id, categoryId, title, description, billId, amount, split));
    }

    private Transaction updateTransactionLocked(
            long id, long categoryId, String title, String description, String billId,
            BigDecimal amount, SplitValues split) {
        if (categoryId < 0) {
            throw new IllegalArgumentException("Category is invalid.");
        }
        if (categoryId != 0 && categoryRepository.findAll().stream()
                .noneMatch(category -> category.id() == categoryId)) {
            throw new IllegalArgumentException("Unknown category (id " + categoryId + ").");
        }
        Transaction existing = transactionRepository.findAll().stream()
                .filter(transaction -> transaction.id() == id)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown transaction (id " + id + ")."));

        String newTitle = title == null ? existing.title() : title.trim();
        if (newTitle == null || newTitle.isEmpty()) {
            throw new IllegalArgumentException("Title is required.");
        }
        BigDecimal newAmount = amount == null ? existing.amount() : amount;
        if (newAmount == null) {
            throw new IllegalArgumentException("Amount is required.");
        }
        String text = description == null ? existing.description() : trimToEmpty(description);
        String reference = billId == null ? existing.billId() : trimToEmpty(billId);

        Map<String, String> changes = new LinkedHashMap<>();
        changes.put("Category_Id", Long.toString(categoryId));
        changes.put("Title", newTitle);
        changes.put("Description", text);
        changes.put("Bill_Id", reference);
        changes.put("Amount", newAmount.toPlainString());

        if (split != null) {
            String splitTitle = split.title() == null ? "" : split.title().trim();
            if (splitTitle.isEmpty()) {
                throw new IllegalArgumentException("Split title is required.");
            }
            if (split.amount() == null) {
                throw new IllegalArgumentException("Split amount is required.");
            }
            BigDecimal splitAmount = split.amount();
            if (newAmount.add(splitAmount).compareTo(existing.amount()) != 0) {
                throw new IllegalArgumentException("The two split amounts must add up to the "
                        + "original amount (" + existing.amount().toPlainString() + ").");
            }
            long nextId = transactionRepository.findAll().stream()
                    .mapToLong(Transaction::id)
                    .max()
                    .orElse(0L) + 1;
            Transaction appended = new Transaction(
                    nextId,
                    categoryId,
                    existing.paymentType(),
                    splitAmount,
                    existing.bankDate(),
                    existing.realDate(),
                    splitTitle,
                    trimToEmpty(split.description()),
                    trimToEmpty(split.billId()));
            if (!transactionRepository.splitAndUpdate(id, changes, appended)) {
                throw new IllegalArgumentException("Unknown transaction (id " + id + ").");
            }
        } else {
            transactionRepository.updateRow("Id", id, changes);
        }
        return new Transaction(
                existing.id(),
                categoryId,
                existing.paymentType(),
                newAmount,
                existing.bankDate(),
                existing.realDate(),
                newTitle,
                text,
                reference);
    }

    /**
     * Sets the category of several saved transactions at once. Every identifier
     * must exist; nothing is written otherwise.
     *
     * @return the number of transactions updated
     */
    public int updateCategory(List<Long> ids, long categoryId) {
        return ledgerLock.call(() -> updateCategoryLocked(ids, categoryId));
    }

    private int updateCategoryLocked(List<Long> ids, long categoryId) {
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException("Select at least one transaction.");
        }
        if (categoryId < 0) {
            throw new IllegalArgumentException("Category is invalid.");
        }
        if (categoryId != 0 && categoryRepository.findAll().stream()
                .noneMatch(category -> category.id() == categoryId)) {
            throw new IllegalArgumentException("Unknown category (id " + categoryId + ").");
        }
        Set<Long> known = transactionRepository.findAll().stream()
                .map(Transaction::id)
                .collect(Collectors.toSet());
        Set<Long> wanted = new HashSet<>(ids);
        for (Long id : wanted) {
            if (!known.contains(id)) {
                throw new IllegalArgumentException("Unknown transaction (id " + id + ").");
            }
        }
        return transactionRepository.updateRows("Id", wanted, Map.of(
                "Category_Id", Long.toString(categoryId)));
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
