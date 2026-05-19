package com.example.productsearch.api;

public record PageResponse(
        int number,
        int size,
        long totalElements,
        int totalPages
) {
}
