package ba.unze.imad.productsearch.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.Refresh;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import ba.unze.imad.productsearch.config.SearchProperties;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class ElasticsearchIndexManager {

    private static final DateTimeFormatter INDEX_SUFFIX_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").withZone(ZoneOffset.UTC);

    private final ElasticsearchClient elasticsearchClient;
    private final SearchProperties searchProperties;
    private final Resource indexTemplateResource;
    private final Clock clock;

    public ElasticsearchIndexManager(
            ElasticsearchClient elasticsearchClient,
            SearchProperties searchProperties,
            @Value("classpath:elasticsearch/products-index-template.json") Resource indexTemplateResource,
            Clock clock
    ) {
        this.elasticsearchClient = elasticsearchClient;
        this.searchProperties = searchProperties;
        this.indexTemplateResource = indexTemplateResource;
        this.clock = clock;
    }

    public synchronized void ensureAliasExists() {
        try {
            if (aliasExists()) {
                return;
            }

            String indexName = nextVersionedIndexName();
            createIndex(indexName);
            elasticsearchClient.indices().putAlias(request -> request
                    .index(indexName)
                    .name(searchProperties.aliasName()));
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to ensure Elasticsearch alias exists", exception);
        }
    }

    public synchronized String createVersionedIndex() {
        try {
            String indexName = nextVersionedIndexName();
            createIndex(indexName);
            return indexName;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to create versioned Elasticsearch index", exception);
        }
    }

    public synchronized void swapAliasTo(String newIndex) {
        try {
            Set<String> currentIndices = currentAliasIndices();
            var request = new co.elastic.clients.elasticsearch.indices.UpdateAliasesRequest.Builder();
            for (String index : currentIndices) {
                request.actions(action -> action.remove(remove -> remove
                        .index(index)
                        .alias(searchProperties.aliasName())));
            }
            request.actions(action -> action.add(add -> add
                    .index(newIndex)
                    .alias(searchProperties.aliasName())));
            elasticsearchClient.indices().updateAliases(request.build());
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to swap Elasticsearch alias", exception);
        }
    }

    public void indexDocument(String indexName, ProductSearchDocument document) {
        try {
            elasticsearchClient.index(request -> request
                    .index(indexName)
                    .id(document.id().toString())
                    .document(document)
                    .refresh(Refresh.WaitFor));
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to index document " + document.id(), exception);
        }
    }

    public void bulkIndex(String indexName, List<ProductSearchDocument> documents) {
        if (documents.isEmpty()) {
            return;
        }

        try {
            var request = new co.elastic.clients.elasticsearch.core.BulkRequest.Builder();
            for (ProductSearchDocument document : documents) {
                request.operations(operation -> operation.index(index -> index
                        .index(indexName)
                        .id(document.id().toString())
                        .document(document)));
            }

            BulkResponse response = elasticsearchClient.bulk(request.build());
            if (response.errors()) {
                String errorMessage = response.items().stream()
                        .filter(item -> item.error() != null)
                        .findFirst()
                        .map(item -> item.error().reason())
                        .orElse("unknown bulk indexing error");
                throw new IllegalStateException("Bulk indexing failed: " + errorMessage);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to bulk index documents", exception);
        }
    }

    public void refresh(String indexName) {
        try {
            elasticsearchClient.indices().refresh(request -> request.index(indexName));
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to refresh Elasticsearch index " + indexName, exception);
        }
    }

    public String aliasName() {
        return searchProperties.aliasName();
    }

    private boolean aliasExists() throws IOException {
        return elasticsearchClient.indices()
                .existsAlias(request -> request.name(searchProperties.aliasName()))
                .value();
    }

    private Set<String> currentAliasIndices() throws IOException {
        if (!aliasExists()) {
            return Set.of();
        }
        return new LinkedHashSet<>(elasticsearchClient.indices()
                .getAlias(request -> request.name(searchProperties.aliasName()))
                .result()
                .keySet());
    }

    private void createIndex(String indexName) throws IOException {
        try (Reader reader = new InputStreamReader(indexTemplateResource.getInputStream(), StandardCharsets.UTF_8)) {
            elasticsearchClient.indices().create(request -> request
                    .index(indexName)
                    .withJson(reader));
        }
    }

    private String nextVersionedIndexName() {
        List<String> pieces = new ArrayList<>();
        pieces.add(searchProperties.indexPrefix());
        pieces.add("v");
        pieces.add(INDEX_SUFFIX_FORMATTER.format(Instant.now(clock)));
        return String.join("-", pieces);
    }
}
