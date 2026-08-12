package ba.unze.imad.productsearch.api;

import ba.unze.imad.productsearch.domain.Product;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProductResponse(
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

    public static ProductResponse from(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getBrand(),
                product.getCategory(),
                product.getPrice(),
                product.getCurrency(),
                product.getStatus().name(),
                product.getTags().stream().sorted().toList(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
