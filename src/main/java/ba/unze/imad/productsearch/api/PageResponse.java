package ba.unze.imad.productsearch.api;

public record PageResponse(
        int number,
        int size,
        long totalElements,
        int totalPages
) {
}
