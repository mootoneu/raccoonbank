package com.raccoonbank.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A one-off spending the user plans to make, stored in planned_spending.csv.
 *
 * @param id         stable identifier assigned when the row is created
 * @param dueDate    optional date on which the spending is due
 * @param title      title of the planned transaction
 * @param amount     expected amount
 * @param categoryId optional reference to a category in categories.csv
 * @param isSpent    whether the spending has already been made (visual only for now)
 */
public record PlannedSpending(
        long id,
        LocalDate dueDate,
        String title,
        BigDecimal amount,
        Long categoryId,
        boolean isSpent) {
}
