package com.example.productsearch.api;

public record ReindexResponse(
        String newIndex,
        long indexedCount,
        boolean aliasSwapped
) {
}
