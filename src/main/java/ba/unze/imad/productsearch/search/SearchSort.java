package ba.unze.imad.productsearch.search;

import java.util.Arrays;

public enum SearchSort {
    RELEVANCE("relevance"),
    PRICE_ASC("price_asc"),
    PRICE_DESC("price_desc"),
    CREATED_AT_DESC("createdAt_desc"),
    UPDATED_AT_DESC("updatedAt_desc");

    private final String value;

    SearchSort(String value) {
        this.value = value;
    }

    public static SearchSort fromValue(String rawValue) {
        return Arrays.stream(values())
                .filter(sort -> sort.value.equals(rawValue))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unsupported sort value: " + rawValue));
    }
}
