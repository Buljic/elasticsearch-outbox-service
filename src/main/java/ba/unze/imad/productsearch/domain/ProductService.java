package ba.unze.imad.productsearch.domain;

import ba.unze.imad.productsearch.api.ProductResponse;
import ba.unze.imad.productsearch.outbox.OutboxEventPublisher;
import ba.unze.imad.productsearch.persistence.ProductRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final OutboxEventPublisher outboxEventPublisher;
    private final Clock clock;

    public ProductService(
            ProductRepository productRepository,
            OutboxEventPublisher outboxEventPublisher,
            Clock clock
    ) {
        this.productRepository = productRepository;
        this.outboxEventPublisher = outboxEventPublisher;
        this.clock = clock;
    }

    @Transactional
    public ProductResponse create(ProductCommand command) {
        validateUniqueSku(command.normalizedSku(), null);

        Instant now = Instant.now(clock);
        Product savedProduct = productRepository.save(new Product(
                UUID.randomUUID(),
                command.normalizedSku(),
                command.normalizedName(),
                command.normalizedDescription(),
                command.normalizedBrand(),
                command.normalizedCategory(),
                command.price(),
                command.normalizedCurrency(),
                command.status(),
                command.normalizedTags(),
                now,
                now
        ));
        outboxEventPublisher.publishProductUpsert(savedProduct.getId(), now);
        return ProductResponse.from(savedProduct);
    }

    @Transactional
    public ProductResponse update(UUID productId, ProductCommand command) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException(productId));

        validateUniqueSku(command.normalizedSku(), productId);

        Instant now = Instant.now(clock);
        product.update(command, now);
        Product savedProduct = productRepository.save(product);
        outboxEventPublisher.publishProductUpsert(savedProduct.getId(), now);
        return ProductResponse.from(savedProduct);
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(UUID productId) {
        return productRepository.findById(productId)
                .map(ProductResponse::from)
                .orElseThrow(() -> new ProductNotFoundException(productId));
    }

    private void validateUniqueSku(String sku, UUID excludedProductId) {
        boolean skuExists = excludedProductId == null
                ? productRepository.existsBySku(sku)
                : productRepository.existsBySkuAndIdNot(sku, excludedProductId);
        if (skuExists) {
            throw new DuplicateSkuException(sku);
        }
    }
}
