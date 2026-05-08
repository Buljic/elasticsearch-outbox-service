package com.example.productsearch.search;

public record ProductSearchCriteria(
        String q,
        int page,
        int size
) {
}
