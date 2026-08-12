package ba.unze.imad.productsearch.search;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProductSearchDocument(
        UUID id,
        String sku,
        String name,
        String description,
        String brand,
        String category,
        BigDecimal price,
        String currency,
        String status,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt
) {
}
