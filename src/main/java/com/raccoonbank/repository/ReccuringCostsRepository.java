package com.raccoonbank.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.raccoonbank.config.RaccoonbankProperties;
import com.raccoonbank.csv.AbstractCsvRepository;
import com.raccoonbank.domain.ReccuringCosts;

@Repository
public class ReccuringCostsRepository extends AbstractCsvRepository<ReccuringCosts> {

    private static final List<String> HEADER = List.of(
            "Id", "Day", "Title", "Amount", "Category_Id");

    public ReccuringCostsRepository(RaccoonbankProperties properties) {
        super(properties.dataPath(), "reccuringcosts.csv", HEADER);
    }

    @Override
    protected ReccuringCosts fromRow(List<String> row) {
        return new ReccuringCosts(
                requiredLong(row, 0, "Id"),
                (int) requiredLong(row, 1, "Day"),
                requiredText(row, 2, "Title"),
                requiredDecimal(row, 3, "Amount"),
                optionalLong(row, 4, 0));
    }

    @Override
    protected List<String> toRow(ReccuringCosts value) {
        return List.of(
                Long.toString(value.id()),
                Integer.toString(value.day()),
                value.title(),
                value.amount() == null ? "" : value.amount().toPlainString(),
                Long.toString(value.categoryId()));
    }
}
