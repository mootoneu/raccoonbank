package com.raccoonbank.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.raccoonbank.config.RaccoonbankProperties;
import com.raccoonbank.csv.AbstractCsvRepository;
import com.raccoonbank.csv.CsvException;
import com.raccoonbank.domain.PlannedSpending;

@Repository
public class PlannedSpendingRepository extends AbstractCsvRepository<PlannedSpending> {

    private static final List<String> HEADER = List.of(
            "Id", "DueDate", "Title", "Amount", "Category_Id", "IsSpent");

    public PlannedSpendingRepository(RaccoonbankProperties properties) {
        super(properties.dataPath(), "planned_spending.csv", HEADER);
    }

    @Override
    protected PlannedSpending fromRow(List<String> row) {
        return new PlannedSpending(
                requiredLong(row, 0, "Id"),
                optionalDate(row, 1, "DueDate"),
                requiredText(row, 2, "Title"),
                requiredDecimal(row, 3, "Amount"),
                optionalCategory(row, 4),
                optionalBoolean(row, 5));
    }

    @Override
    protected List<String> toRow(PlannedSpending value) {
        return List.of(
                Long.toString(value.id()),
                value.dueDate() == null ? "" : value.dueDate().toString(),
                value.title(),
                value.amount() == null ? "" : value.amount().toPlainString(),
                value.categoryId() == null ? "" : Long.toString(value.categoryId()),
                Boolean.toString(value.isSpent()));
    }

    private static Long optionalCategory(List<String> row, int index) {
        String value = text(row, index);
        if (value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            throw new CsvException("Category_Id is not a valid integer: '" + value + "'");
        }
    }
}
