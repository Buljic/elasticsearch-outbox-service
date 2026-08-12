package ba.unze.imad.productsearch.search;

import ba.unze.imad.productsearch.api.SearchHitResponse;
import ba.unze.imad.productsearch.domain.Product;
import org.springframework.stereotype.Component;

@Component
public class ProductSearchMapper {

    public ProductSearchDocument toDocument(Product product) {
        return new ProductSearchDocument(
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

    public SearchHitResponse toSearchHit(ProductSearchDocument document) {
        return new SearchHitResponse(
                document.id(),
                document.sku(),
                document.name(),
                document.description(),
                document.brand(),
                document.category(),
                document.price(),
                document.currency(),
                document.status(),
                document.tags(),
                document.createdAt(),
                document.updatedAt()
        );
    }
}
