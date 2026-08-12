package ba.unze.imad.productsearch.api;

import java.util.List;

public record ProductSearchResponse(
        List<SearchHitResponse> items,
        PageResponse page,
        SearchFacetResponse facets,
        long tookMs
) {
}
