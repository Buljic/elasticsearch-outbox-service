package ba.unze.imad.productsearch.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import ba.unze.imad.productsearch.api.FacetBucketResponse;
import ba.unze.imad.productsearch.api.PageResponse;
import ba.unze.imad.productsearch.api.ProductSearchResponse;
import ba.unze.imad.productsearch.api.SearchFacetResponse;
import ba.unze.imad.productsearch.api.SearchHitResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class ProductSearchService {

    private static final String BRANDS_AGG = "brands";
    private static final String CATEGORIES_AGG = "categories";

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
        if (criteria.minPrice() != null && criteria.maxPrice() != null
                && criteria.minPrice().compareTo(criteria.maxPrice()) > 0) {
            throw new IllegalArgumentException("minPrice cannot be greater than maxPrice");
        }

        elasticsearchIndexManager.ensureAliasExists();
        SearchSort searchSort = SearchSort.fromValue(criteria.sort());

        try {
            SearchResponse<ProductSearchDocument> response = elasticsearchClient.search(request -> {
                        request.index(elasticsearchIndexManager.aliasName())
                                .from(criteria.page() * criteria.size())
                                .size(criteria.size())
                                .trackTotalHits(track -> track.enabled(true))
                                .query(buildQuery(criteria))
                                .aggregations(BRANDS_AGG, aggregation -> aggregation
                                        .terms(terms -> terms.field("brand").size(20)))
                                .aggregations(CATEGORIES_AGG, aggregation -> aggregation
                                        .terms(terms -> terms.field("category").size(20)));
                        applySort(request, searchSort, criteria);
                        return request;
                    },
                    ProductSearchDocument.class
            );

            long totalElements = response.hits().total() == null ? response.hits().hits().size() : response.hits().total().value();
            int totalPages = (int) Math.ceil((double) totalElements / criteria.size());
            List<SearchHitResponse> items = response.hits().hits().stream()
                    .map(hit -> hit.source())
                    .filter(source -> source != null)
                    .map(productSearchMapper::toSearchHit)
                    .toList();

            return new ProductSearchResponse(
                    items,
                    new PageResponse(criteria.page(), criteria.size(), totalElements, totalPages),
                    new SearchFacetResponse(
                            toBuckets(response, BRANDS_AGG),
                            toBuckets(response, CATEGORIES_AGG)
                    ),
                    response.took()
            );
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to search Elasticsearch", exception);
        }
    }

    private Query buildQuery(ProductSearchCriteria criteria) {
        List<Query> filters = new ArrayList<>();
        if (StringUtils.hasText(criteria.category())) {
            filters.add(Query.of(query -> query.term(term -> term.field("category").value(normalizeFilter(criteria.category())))));
        }
        if (StringUtils.hasText(criteria.brand())) {
            filters.add(Query.of(query -> query.term(term -> term.field("brand").value(normalizeFilter(criteria.brand())))));
        }
        if (criteria.status() != null) {
            filters.add(Query.of(query -> query.term(term -> term.field("status").value(criteria.status().name()))));
        }
        if (criteria.tags() != null && !criteria.tags().isEmpty()) {
            filters.add(Query.of(query -> query.terms(terms -> terms
                    .field("tags")
                    .terms(values -> values.value(criteria.tags().stream()
                            .filter(StringUtils::hasText)
                            .map(this::normalizeFilter)
                            .map(FieldValue::of)
                            .toList())))));
        }
        if (criteria.minPrice() != null || criteria.maxPrice() != null) {
            filters.add(Query.of(query -> query.range(range -> range
                    .number(number -> {
                        number.field("price");
                        if (criteria.minPrice() != null) {
                            number.gte(criteria.minPrice().doubleValue());
                        }
                        if (criteria.maxPrice() != null) {
                            number.lte(criteria.maxPrice().doubleValue());
                        }
                        return number;
                    }))));
        }

        return Query.of(query -> query.bool(bool -> {
            if (StringUtils.hasText(criteria.q())) {
                bool.must(must -> must.multiMatch(multiMatch -> multiMatch
                        .query(criteria.q())
                        .fields("name^5", "brand.search^3", "description")
                        .fuzziness("AUTO")));
                bool.should(should -> should.term(term -> term
                        .field("sku")
                        .value(criteria.q().trim().toUpperCase(Locale.ROOT))
                        .boost(12.0f)));
            } else {
                bool.must(must -> must.matchAll(matchAll -> matchAll));
            }

            for (Query filter : filters) {
                bool.filter(filter);
            }
            return bool;
        }));
    }

    private void applySort(
            co.elastic.clients.elasticsearch.core.SearchRequest.Builder request,
            SearchSort searchSort,
            ProductSearchCriteria criteria
    ) {
        switch (searchSort) {
            case PRICE_ASC -> request.sort(sort -> sort.field(field -> field.field("price").order(SortOrder.Asc)));
            case PRICE_DESC -> request.sort(sort -> sort.field(field -> field.field("price").order(SortOrder.Desc)));
            case CREATED_AT_DESC -> request.sort(sort -> sort.field(field -> field.field("createdAt").order(SortOrder.Desc)));
            case UPDATED_AT_DESC -> request.sort(sort -> sort.field(field -> field.field("updatedAt").order(SortOrder.Desc)));
            case RELEVANCE -> {
                if (!StringUtils.hasText(criteria.q())) {
                    request.sort(sort -> sort.field(field -> field.field("updatedAt").order(SortOrder.Desc)));
                }
            }
        }
    }

    private List<FacetBucketResponse> toBuckets(SearchResponse<ProductSearchDocument> response, String aggregationName) {
        if (response.aggregations() == null || response.aggregations().get(aggregationName) == null) {
            return List.of();
        }
        return response.aggregations().get(aggregationName).sterms().buckets().array().stream()
                .map(bucket -> new FacetBucketResponse(bucket.key().stringValue(), bucket.docCount()))
                .toList();
    }

    private String normalizeFilter(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
