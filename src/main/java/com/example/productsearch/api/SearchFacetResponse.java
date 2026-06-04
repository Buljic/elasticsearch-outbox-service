package com.example.productsearch.api;

import java.util.List;

public record SearchFacetResponse(
        List<FacetBucketResponse> brands,
        List<FacetBucketResponse> categories
) {
}
