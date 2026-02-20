package com.example.productsearch.domain;

import com.example.productsearch.api.ProductResponse;
import com.example.productsearch.persistence.ProductRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final Clock clock;

    public ProductService(ProductRepository productRepository, Clock clock) {
        this.productRepository = productRepository;
        this.clock = clock;
    }

    @Transactional
    public ProductResponse create(ProductCommand command) {
        String normalizedSku = command.normalizedSku();
        if (productRepository.existsBySku(normalizedSku)) {
            throw new DuplicateSkuException(normalizedSku);
        }

        Instant now = Instant.now(clock);
        Product savedProduct = productRepository.save(new Product(
                UUID.randomUUID(),
                normalizedSku,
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
        return ProductResponse.from(savedProduct);
    }

    @Transactional
    public ProductResponse update(UUID productId, ProductCommand command) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException(productId));

        String normalizedSku = command.normalizedSku();
        if (productRepository.existsBySkuAndIdNot(normalizedSku, productId)) {
            throw new DuplicateSkuException(normalizedSku);
        }

        Instant now = Instant.now(clock);
        product.update(command, now);
        return ProductResponse.from(productRepository.save(product));
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(UUID productId) {
        return productRepository.findById(productId)
                .map(ProductResponse::from)
                .orElseThrow(() -> new ProductNotFoundException(productId));
    }
}
