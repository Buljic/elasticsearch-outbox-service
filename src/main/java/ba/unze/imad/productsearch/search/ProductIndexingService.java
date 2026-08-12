package ba.unze.imad.productsearch.search;

import ba.unze.imad.productsearch.domain.Product;
import ba.unze.imad.productsearch.domain.ProductNotFoundException;
import ba.unze.imad.productsearch.persistence.ProductRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductIndexingService {

    private final ProductRepository productRepository;
    private final ProductSearchMapper productSearchMapper;
    private final ElasticsearchIndexManager elasticsearchIndexManager;

    public ProductIndexingService(
            ProductRepository productRepository,
            ProductSearchMapper productSearchMapper,
            ElasticsearchIndexManager elasticsearchIndexManager
    ) {
        this.productRepository = productRepository;
        this.productSearchMapper = productSearchMapper;
        this.elasticsearchIndexManager = elasticsearchIndexManager;
    }

    @Transactional(readOnly = true)
    public void upsertProduct(UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException(productId));

        elasticsearchIndexManager.ensureAliasExists();
        elasticsearchIndexManager.indexDocument(
                elasticsearchIndexManager.aliasName(),
                productSearchMapper.toDocument(product)
        );
    }

    @Transactional(readOnly = true)
    public void bulkIndexProducts(String targetIndex, List<Product> products) {
        elasticsearchIndexManager.bulkIndex(
                targetIndex,
                products.stream().map(productSearchMapper::toDocument).toList()
        );
    }
}
