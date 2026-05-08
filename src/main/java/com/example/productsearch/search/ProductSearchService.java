package com.example.productsearch.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import com.example.productsearch.api.ProductSearchResponse;
import com.example.productsearch.api.SearchHitResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class ProductSearchService {

    private final ElasticsearchClient elasticsearchClient;
    private final ElasticsearchIndexManager elasticsearchIndexManager;
    private final ProductSearchMapper productSearchMapper;

    public ProductSearchService(
            ElasticsearchClient elasticsearchClient,
            ElasticsearchIndexManager elasticsearchIndexManager,
            ProductSearchMapper productSearchMapper
    ) {
        this.elasticsearchClient = elasticsearchClient;
        this.elasticsearchIndexManager = elasticsearchIndexManager;
        this.productSearchMapper = productSearchMapper;
    }

    public ProductSearchResponse search(ProductSearchCriteria criteria) {
        elasticsearchIndexManager.ensureAliasExists();

        try {
            SearchResponse<ProductSearchDocument> response = elasticsearchClient.search(request -> request
                            .index(elasticsearchIndexManager.aliasName())
                            .from(criteria.page() * criteria.size())
                            .size(criteria.size())
                            .trackTotalHits(track -> track.enabled(true))
                            .query(query -> {
                                if (StringUtils.hasText(criteria.q())) {
                                    return query.bool(bool -> bool
                                            .must(must -> must.multiMatch(multiMatch -> multiMatch
                                                    .query(criteria.q())
                                                    .fields("name^5", "brand.search^3", "description")
                                                    .fuzziness("AUTO")))
                                            .should(should -> should.term(term -> term
                                                    .field("sku")
                                                    .value(criteria.q().trim().toUpperCase())
                                                    .boost(12.0f))));
                                }
                                return query.matchAll(matchAll -> matchAll);
                            }),
                    ProductSearchDocument.class
            );

            List<SearchHitResponse> items = response.hits().hits().stream()
                    .map(hit -> hit.source())
                    .filter(source -> source != null)
                    .map(productSearchMapper::toSearchHit)
                    .toList();

            return new ProductSearchResponse(items, response.took());
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to search Elasticsearch", exception);
        }
    }
}
