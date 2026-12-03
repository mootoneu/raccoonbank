package com.raccoonbank.domain;

/**
 * A transaction category, stored in categories.csv.
 *
 * <p>Categories are grouped explicitly. Within a group, the category with
 * {@code subId == 0} is the group root, and {@code groupName} is that root's
 * name. The category identifiers follow the same layout: {@code id} is
 * {@code groupId * 100 + subId}.</p>
 *
 * @param id        identifier, 0 is reserved for "uncategorized" and 8888 for
 *                  "Exceptional expanse"
 * @param groupId   identifier of the group this category belongs to
 * @param subId     position inside the group, 0 for the group root
 * @param groupName display name of the group root
 * @param name      display name
 * @param color     CSS hexadecimal color used as background in the UI
 */
public record Category(
        long id,
        long groupId,
        long subId,
        String groupName,
        String name,
        String color) {

    /** Neutral color used when a category has none. */
    public static final String DEFAULT_COLOR = "#78909C";

    /** Reserved id for exceptional expanses, excluded from statistics by default. */
    public static final long EXCEPTIONAL_EXPANSE_ID = 8888L;
    public static final String EXCEPTIONAL_EXPANSE_NAME = "Exceptional expanse";
    public static final String EXCEPTIONAL_EXPANSE_COLOR = "#B9422C";

    /** The special category row added to ledgers that predate the feature. */
    public static Category exceptionalExpanse() {
        return new Category(EXCEPTIONAL_EXPANSE_ID, 88L, 88L,
                EXCEPTIONAL_EXPANSE_NAME, EXCEPTIONAL_EXPANSE_NAME, EXCEPTIONAL_EXPANSE_COLOR);
    }
}
