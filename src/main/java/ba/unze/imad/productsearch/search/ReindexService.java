package ba.unze.imad.productsearch.search;

import ba.unze.imad.productsearch.api.ReindexResponse;
import ba.unze.imad.productsearch.domain.Product;
import ba.unze.imad.productsearch.persistence.ProductRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReindexService {

    private final ProductRepository productRepository;
    private final ProductIndexingService productIndexingService;
    private final ElasticsearchIndexManager elasticsearchIndexManager;
    private final ba.unze.imad.productsearch.config.SearchProperties searchProperties;

    public ReindexService(
            ProductRepository productRepository,
            ProductIndexingService productIndexingService,
            ElasticsearchIndexManager elasticsearchIndexManager,
            ba.unze.imad.productsearch.config.SearchProperties searchProperties
    ) {
        this.productRepository = productRepository;
        this.productIndexingService = productIndexingService;
        this.elasticsearchIndexManager = elasticsearchIndexManager;
        this.searchProperties = searchProperties;
    }

    @Transactional(readOnly = true)
    public ReindexResponse reindexAllProducts() {
        String newIndex = elasticsearchIndexManager.createVersionedIndex();
        long indexedCount = 0L;
        int pageNumber = 0;
        Page<Product> page;

        do {
            page = productRepository.findAll(PageRequest.of(
                    pageNumber,
                    searchProperties.reindexBatchSize(),
                    Sort.by(Sort.Direction.ASC, "id")
            ));
            productIndexingService.bulkIndexProducts(newIndex, page.getContent());
            indexedCount += page.getNumberOfElements();
            pageNumber++;
        } while (page.hasNext());

        elasticsearchIndexManager.refresh(newIndex);
        elasticsearchIndexManager.swapAliasTo(newIndex);
        elasticsearchIndexManager.refresh(elasticsearchIndexManager.aliasName());
        return new ReindexResponse(newIndex, indexedCount, true);
    }
}
