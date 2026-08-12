package ba.unze.imad.productsearch.search;

import ba.unze.imad.productsearch.domain.ProductStatus;
import java.math.BigDecimal;
import java.util.List;

public record ProductSearchCriteria(
        String q,
        String brand,
        String category,
        ProductStatus status,
        List<String> tags,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        String sort,
        int page,
        int size
) {
}
