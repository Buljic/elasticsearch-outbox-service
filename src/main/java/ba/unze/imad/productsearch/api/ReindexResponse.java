package ba.unze.imad.productsearch.api;

public record ReindexResponse(
        String newIndex,
        long indexedCount,
        boolean aliasSwapped
) {
}
