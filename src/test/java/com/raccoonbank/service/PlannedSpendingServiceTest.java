package com.raccoonbank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.raccoonbank.config.RaccoonbankProperties;
import com.raccoonbank.domain.Category;
import com.raccoonbank.domain.PlannedSpending;
import com.raccoonbank.repository.CategoryRepository;
import com.raccoonbank.repository.PlannedSpendingRepository;
import com.raccoonbank.service.PlannedSpendingService.Entry;

class PlannedSpendingServiceTest {

    @TempDir
    Path tempDir;

    private PlannedSpendingService service;
    private PlannedSpendingRepository repository;

    @BeforeEach
    void setUp() {
        RaccoonbankProperties properties = new RaccoonbankProperties(tempDir.toString());
        CategoryRepository categoryRepository = new CategoryRepository(properties);
        categoryRepository.appendAll(List.of(
                new Category(490, 4, 90, "Loisir", "Lego", "#69F5E2"),
                new Category(510, 5, 10, "Maison", "Meuble", "#FFAC43")));
        repository = new PlannedSpendingRepository(properties);
        service = new PlannedSpendingService(repository, categoryRepository, new LedgerLock());
    }

    @Test
    void readsOptionalDueDateAndCategory() {
        repository.appendAll(List.of(
                new PlannedSpending(1, LocalDate.of(2026, 11, 27), "Lego sets",
                        new BigDecimal("79.97"), 490L, false),
                new PlannedSpending(2, null, "Floki vaccin", new BigDecimal("300"), null, false)));

        List<Entry> all = service.findAll();

        assertEquals(new PlannedSpending(1, LocalDate.of(2026, 11, 27), "Lego sets",
                new BigDecimal("79.97"), 490L, false), all.get(0).spending());
        assertNull(all.get(1).spending().dueDate());
        assertNull(all.get(1).spending().categoryId());
    }

    @Test
    void sortsByDueDateWithUndatedItemsLast() {
        service.create(LocalDate.of(2026, 11, 30), "TV", new BigDecimal("499.99"), 510L, false);
        service.create(null, "Floki vaccin", new BigDecimal("300"), null, false);
        service.create(LocalDate.of(2026, 11, 27), "Lego sets", new BigDecimal("79.97"), 490L, false);

        assertEquals(List.of("Lego sets", "TV", "Floki vaccin"),
                service.findAll().stream().map(entry -> entry.spending().title()).toList());
        assertEquals(List.of(0, 1, 2),
                service.findAll().stream().map(Entry::index).toList());
        assertEquals(List.of(3L, 1L, 2L),
                service.findAll().stream().map(entry -> entry.spending().id()).toList());
    }

    @Test
    void createsAndWritesTheExpectedCsv() throws Exception {
        Entry created = service.create(
                LocalDate.of(2026, 11, 27), "  Lego   sets ", new BigDecimal("79.97"), 490L, false);

        assertEquals(new PlannedSpending(1, LocalDate.of(2026, 11, 27), "Lego sets",
                new BigDecimal("79.97"), 490L, false), created.spending());
        assertEquals(0, created.index());
        assertEquals(List.of(
                "Id,DueDate,Title,Amount,Category_Id,IsSpent",
                "1,2026-11-27,Lego sets,79.97,490,false"),
                Files.readAllLines(tempDir.resolve("planned_spending.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void keepsOptionalColumnsBlank() throws Exception {
        service.create(null, "Floki vaccin", new BigDecimal("300"), null, false);

        assertEquals(List.of(
                "Id,DueDate,Title,Amount,Category_Id,IsSpent",
                "1,,Floki vaccin,300,,false"),
                Files.readAllLines(tempDir.resolve("planned_spending.csv"), StandardCharsets.UTF_8));
    }

    @Test
    void updatesTheItemIdentifiedByIdEvenWhenSortingChanges() {
        Entry lego = service.create(
                LocalDate.of(2026, 11, 27), "Lego sets", new BigDecimal("79.97"), 490L, false);
        Entry floki = service.create(null, "Floki vaccin", new BigDecimal("300"), null, false);
        assertEquals(1, service.findAll().stream()
                .filter(entry -> entry.spending().id() == floki.spending().id())
                .findFirst().orElseThrow().index());

        Entry updated = service.update(floki.spending().id(), LocalDate.of(2026, 12, 1),
                "Floki vaccin", new BigDecimal("350.50"), 510L, true);

        assertEquals(new PlannedSpending(floki.spending().id(), LocalDate.of(2026, 12, 1),
                "Floki vaccin", new BigDecimal("350.50"), 510L, true), updated.spending());
        assertEquals(lego.spending().id(), service.findAll().get(0).spending().id());
        assertEquals(floki.spending().id(), service.findAll().get(1).spending().id());
    }

    @Test
    void deletesTheItemIdentifiedById() {
        service.create(LocalDate.of(2026, 11, 27), "Lego sets", new BigDecimal("79.97"), 490L, false);
        Entry floki = service.create(null, "Floki vaccin", new BigDecimal("300"), null, false);

        service.delete(floki.spending().id());

        assertEquals(1, service.findAll().size());
        assertEquals("Lego sets", service.findAll().get(0).spending().title());
    }

    @Test
    void rejectsUnknownIds() {
        assertThrows(IllegalArgumentException.class, () -> service.delete(999));
        assertThrows(IllegalArgumentException.class,
                () -> service.update(999, null, "TV", new BigDecimal("1"), null, false));
    }

    @Test
    void createReturnsItsRowWithOneLedgerReadInsideTheLock() {
        PlannedSpendingRepository mockRepository = mock(PlannedSpendingRepository.class);
        CategoryRepository mockCategories = mock(CategoryRepository.class);
        when(mockRepository.findAll()).thenReturn(List.of());
        when(mockCategories.findAll()).thenReturn(List.of(
                new Category(490, 4, 90, "Loisir", "Lego", "#69F5E2")));
        PlannedSpendingService mockService =
                new PlannedSpendingService(mockRepository, mockCategories, new LedgerLock());

        Entry created = mockService.create(null, "TV", new BigDecimal("10"), 490L, false);

        assertEquals(1L, created.spending().id());
        assertEquals(0, created.index());
        verify(mockRepository, times(1)).findAll();
    }

    @Test
    void validatesTitleAmountAndCategory() {
        assertThrows(IllegalArgumentException.class,
                () -> service.create(null, "  ", new BigDecimal("1"), null, false));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(null, "TV", null, null, false));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(null, "TV", new BigDecimal("1"), 999L, false));
    }

    @Test
    void persistsTheSpentFlag() throws Exception {
        service.create(null, "Already paid", new BigDecimal("25"), null, true);

        assertTrue(service.findAll().get(0).spending().isSpent());
        assertEquals(List.of(
                "Id,DueDate,Title,Amount,Category_Id,IsSpent",
                "1,,Already paid,25,,true"),
                Files.readAllLines(tempDir.resolve("planned_spending.csv"), StandardCharsets.UTF_8));
    }
}
