package com.raccoonbank.util;

/**
 * The one implementation of the whitespace rule used for user-entered names,
 * titles, patterns and descriptions: trim the ends and collapse inner runs of
 * whitespace to a single space.
 */
public final class Text {

    private Text() {
    }

    public static String collapseSpaces(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }
}
