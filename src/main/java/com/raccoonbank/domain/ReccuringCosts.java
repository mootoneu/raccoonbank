package com.raccoonbank.domain;

import java.math.BigDecimal;

/**
 * An expected recurring cost, stored in reccuringcosts.csv.
 *
 * <p>The id is a stable identifier assigned when the row is created. The title
 * is still used to match saved transactions when the UI computes the spent
 * amount, but renaming a cost no longer changes what identifies the row.</p>
 *
 * @param id         stable identifier
 * @param day        typical day of the month on which the cost occurs
 * @param title      title used to match saved transactions
 * @param amount     expected amount
 * @param categoryId reference to the expected category in categories.csv
 */
public record ReccuringCosts(
        long id,
        int day,
        String title,
        BigDecimal amount,
        long categoryId) {
}
