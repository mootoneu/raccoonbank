package com.raccoonbank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.raccoonbank.config.RaccoonbankProperties;
import com.raccoonbank.domain.Category;
import com.raccoonbank.domain.Transaction;
import com.raccoonbank.repository.CategoryRepository;
import com.raccoonbank.repository.TransactionRepository;

class TransactionUpdateTest {

    @TempDir
    Path tempDir;

    private TransactionRepository transactionRepository;
    private TransactionService service;

    @BeforeEach
    void setUp() {
        RaccoonbankProperties properties = new RaccoonbankProperties(tempDir.toString());
        CategoryRepository categoryRepository = new CategoryRepository(properties);
        categoryRepository.appendAll(List.of(
                new Category(10, 0, 10, "Groceries", "Groceries", "#2E7D32"),
                new Category(20, 0, 20, "Income", "Income", "#1B5E20")));
        transactionRepository = new TransactionRepository(properties);
        transactionRepository.appendAll(List.of(
                new Transaction(1, 10, "CARD", new BigDecimal("-12.50"),
                        LocalDate.of(2026, 1, 3), LocalDate.of(2026, 1, 4),
                        "CARREFOUR, PARIS", "old note", "B1"),
                new Transaction(2, 0, "DEBIT", new BigDecimal("-3.00"),
                        LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 5),
                        "BANK FEE", "", "")));
        service = new TransactionService(transactionRepository, categoryRepository, new LedgerLock());
    }

    @Test
    void updatesOnlyTheCategoryAndDescription() {
        Transaction updated = service.updateTransaction(
                1, 20, null, "  Refund  ", null, null, null);

        assertEquals(new Transaction(1, 20, "CARD", new BigDecimal("-12.50"),
                LocalDate.of(2026, 1, 3), LocalDate.of(2026, 1, 4),
                "CARREFOUR, PARIS", "Refund", "B1"), updated);
        assertEquals(updated, transactionRepository.findAll().get(0));
        assertEquals(new Transaction(2, 0, "DEBIT", new BigDecimal("-3.00"),
                LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 5),
                "BANK FEE", "", ""), transactionRepository.findAll().get(1));
    }

    @Test
    void updatesTheReferenceAndKeepsItWhenNotGiven() {
        Transaction updated = service.updateTransaction(
                1, 10, null, "old note", " REF-42 ", null, null);

        assertEquals("REF-42", updated.billId());
        assertEquals("REF-42", transactionRepository.findAll().get(0).billId());
        assertEquals("REF-42", service.updateTransaction(
                1, 10, null, "old note", null, null, null).billId());
    }

    @Test
    void allowsUncategorizedAndAnEmptyDescription() {
        Transaction updated = service.updateTransaction(1, 0, null, "", null, null, null);

        assertEquals(0L, updated.categoryId());
        assertEquals("", updated.description());
    }

    @Test
    void updatesTheTitleAndAmount() {
        Transaction updated = service.updateTransaction(
                1, 10, "  Refund  ", "note", "REF-9", new BigDecimal("-8.00"), null);

        assertEquals(new Transaction(1, 10, "CARD", new BigDecimal("-8.00"),
                LocalDate.of(2026, 1, 3), LocalDate.of(2026, 1, 4),
                "Refund", "note", "REF-9"), updated);
        assertEquals(updated, transactionRepository.findAll().stream()
                .filter(transaction -> transaction.id() == 1).findFirst().orElseThrow());
    }

    @Test
    void readsBillIdZeroAsLiteralText() {
        transactionRepository.appendAll(List.of(new Transaction(9, 0, "DEBIT",
                new BigDecimal("-1.00"), LocalDate.of(2026, 1, 6), LocalDate.of(2026, 1, 6),
                "ZERO BILL", "", "0")));

        assertEquals("0", transactionRepository.findAll().stream()
                .filter(transaction -> transaction.id() == 9).findFirst().orElseThrow().billId());
    }

    @Test
    void changesTheCategoryThroughTheProductionUpdatePath() {
        Transaction updated = service.updateTransaction(
                1, 20, "GROCERIES", "note", "B1", new BigDecimal("-12.50"), null);

        assertEquals(20L, updated.categoryId());
        assertEquals(20L, transactionRepository.findAll().stream()
                .filter(transaction -> transaction.id() == 1).findFirst().orElseThrow().categoryId());
    }

    @Test
    void splitsATransactionIntoTwoRows() {
        Transaction updated = service.updateTransaction(
                1, 10, "First part", "note", "B1", new BigDecimal("-5.00"),
                new TransactionService.SplitValues("Second part", "  split note  ", "B2",
                        new BigDecimal("-7.50")));

        assertEquals(new Transaction(1, 10, "CARD", new BigDecimal("-5.00"),
                LocalDate.of(2026, 1, 3), LocalDate.of(2026, 1, 4),
                "First part", "note", "B1"), updated);
        List<Transaction> rows = transactionRepository.findAll();
        assertEquals(3, rows.size());
        assertEquals(new Transaction(3, 10, "CARD", new BigDecimal("-7.50"),
                LocalDate.of(2026, 1, 3), LocalDate.of(2026, 1, 4),
                "Second part", "split note", "B2"), rows.stream()
                .filter(transaction -> transaction.id() == 3).findFirst().orElseThrow());
    }

    @Test
    void rejectsASplitWhosePartsDoNotAddUpAndWritesNothing() {
        int before = transactionRepository.findAll().size();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateTransaction(1, 10, "First part", "note", "B1",
                        new BigDecimal("-5.00"),
                        new TransactionService.SplitValues("Second part", "", "B2",
                                new BigDecimal("-8.00"))));

        assertTrue(ex.getMessage().contains("add up"));
        assertEquals(before, transactionRepository.findAll().size());
        assertEquals(0, transactionRepository.findAll().get(0).amount()
                .compareTo(new BigDecimal("-12.50")));
    }

    @Test
    void splitRowUsesTheEditedCategory() {
        service.updateTransaction(1, 20, "First part", "note", "B1",
                new BigDecimal("-5.00"),
                new TransactionService.SplitValues("Second part", "", "B2", new BigDecimal("-7.50")));

        assertTrue(transactionRepository.findAll().stream()
                .filter(transaction -> transaction.id() == 1 || transaction.id() == 3)
                .allMatch(transaction -> transaction.categoryId() == 20));
    }

    @Test
    void setsTheCategoryOfSeveralTransactionsAtOnce() {
        int updated = service.updateCategory(List.of(1L, 2L), 20);

        assertEquals(2, updated);
        assertEquals(20L, transactionRepository.findAll().get(0).categoryId());
        assertEquals(20L, transactionRepository.findAll().get(1).categoryId());
        assertEquals("old note", transactionRepository.findAll().get(0).description());
    }

    @Test
    void writesNothingWhenAnyIdIsUnknown() {
        assertThrows(IllegalArgumentException.class, () -> service.updateCategory(List.of(1L, 42L), 20));

        assertEquals(10L, transactionRepository.findAll().get(0).categoryId());
    }

    @Test
    void rejectsUnknownCategoriesAndTransactions() {
        assertThrows(IllegalArgumentException.class,
                () -> service.updateTransaction(1, 99, null, "", null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.updateTransaction(1, -1, null, "", null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.updateTransaction(42, 10, null, "", null, null, null));
    }
}
