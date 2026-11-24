package com.raccoonbank.config;

import java.util.List;

/** The single list of CSV files that make up a RaccoonBank data directory. */
public final class DataFiles {

    public static final List<String> NAMES = List.of(
            "transactions.csv", "categories.csv", "defaultcategories.csv",
            "reccuringcosts.csv", "planned_spending.csv");

    private DataFiles() {
    }
}
