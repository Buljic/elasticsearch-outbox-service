package com.example.productsearch.api;

import java.util.List;

public record ProductSearchResponse(
        List<SearchHitResponse> items,
        long tookMs
) {
}
