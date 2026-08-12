package ba.unze.imad.productsearch;

import ba.unze.imad.productsearch.domain.OutboxEvent;
import ba.unze.imad.productsearch.outbox.OutboxDispatcherService;
import ba.unze.imad.productsearch.persistence.OutboxEventRepository;
import ba.unze.imad.productsearch.persistence.ProductRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.ResponseException;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class ProductSearchIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18.2");

    @Container
    static ElasticsearchContainer elasticsearch = new ElasticsearchContainer(
            "docker.elastic.co/elasticsearch/elasticsearch:8.19.0")
            .withStartupTimeout(Duration.ofMinutes(3))
            .withEnv("xpack.security.enabled", "false")
            .withEnv("action.destructive_requires_name", "false")
            .withEnv("discovery.type", "single-node")
            .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("app.elasticsearch.uri", () -> "http://" + elasticsearch.getHttpHostAddress());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private OutboxDispatcherService outboxDispatcherService;

    @Autowired
    private RestClient restClient;

    @AfterEach
    void cleanUp() throws Exception {
        outboxEventRepository.deleteAll();
        productRepository.deleteAll();
        deleteSearchIndexes();
    }

    @Test
    void createProductPersistsCanonicalRecordAndOutboxEvent() throws Exception {
        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("SKU-001", "iPhone 15 Pro", "apple", "phones", "999.99", List.of("flagship"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("SKU-001"))
                .andExpect(jsonPath("$.brand").value("apple"))
                .andExpect(jsonPath("$.category").value("phones"));

        assertThat(productRepository.count()).isEqualTo(1);
        assertThat(outboxEventRepository.count()).isEqualTo(1);
        OutboxEvent event = outboxEventRepository.findAll().getFirst();
        assertThat(event.getStatus().name()).isEqualTo("PENDING");
    }

    @Test
    void searchOnlyReflectsChangesAfterOutboxIndexerRuns() throws Exception {
        JsonNode created = createProduct("IPHONE-15-PRO", "iPhone 15 Pro", "apple", "phones", "1499.00", List.of("flagship"));
        String productId = created.get("id").asText();

        mockMvc.perform(get("/products/" + productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("IPHONE-15-PRO"));

        mockMvc.perform(get("/search").param("q", "iphon"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));

        outboxDispatcherService.dispatchPendingEvents();

        mockMvc.perform(get("/search").param("q", "iphon"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].sku").value("IPHONE-15-PRO"))
                .andExpect(jsonPath("$.facets.brands[0].key").value("apple"))
                .andExpect(jsonPath("$.facets.categories[0].key").value("phones"));
    }

    @Test
    void searchSupportsFiltersSortingPaginationAndFacets() throws Exception {
        createProduct("IPHONE-15", "iPhone 15", "apple", "phones", "999.00", List.of("flagship"));
        createProduct("IPHONE-15-PRO", "iPhone 15 Pro", "apple", "phones", "1499.00", List.of("flagship", "premium"));
        createProduct("PIXEL-9", "Google Pixel 9", "google", "phones", "899.00", List.of("android"));
        outboxDispatcherService.dispatchPendingEvents();

        mockMvc.perform(get("/search")
                        .param("q", "phone")
                        .param("category", "phones")
                        .param("brand", "apple")
                        .param("minPrice", "900")
                        .param("maxPrice", "1600")
                        .param("sort", "price_asc")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].sku").value("IPHONE-15"))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.page.totalPages").value(2))
                .andExpect(jsonPath("$.facets.brands[0].key").value("apple"))
                .andExpect(jsonPath("$.facets.brands[0].count").value(2))
                .andExpect(jsonPath("$.facets.categories[0].key").value("phones"));

        mockMvc.perform(get("/search")
                        .param("q", "phone")
                        .param("category", "phones")
                        .param("brand", "apple")
                        .param("sort", "price_asc")
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].sku").value("IPHONE-15-PRO"));
    }

    @Test
    void exactSkuBoostRanksAheadOfPlainTextMatches() throws Exception {
        createProduct("IPHONE-15-PRO", "iPhone 15 Pro", "apple", "phones", "1499.00", List.of("flagship"));
        createProduct("CASE-IPHONE-15-PRO", "Case for iPhone 15 Pro", "spigen", "accessories", "49.00", List.of("case"));
        outboxDispatcherService.dispatchPendingEvents();

        mockMvc.perform(get("/search").param("q", "IPHONE-15-PRO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].sku").value("IPHONE-15-PRO"));
    }

    @Test
    void reindexCreatesNewVersionedIndexAndKeepsSearchWorking() throws Exception {
        createProduct("IPHONE-15", "iPhone 15", "apple", "phones", "999.00", List.of("flagship"));
        outboxDispatcherService.dispatchPendingEvents();

        mockMvc.perform(post("/reindex"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newIndex").value(org.hamcrest.Matchers.startsWith("products-v")))
                .andExpect(jsonPath("$.indexedCount").value(1))
                .andExpect(jsonPath("$.aliasSwapped").value(true));

        mockMvc.perform(get("/search").param("q", "iphone"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].sku").value("IPHONE-15"));
    }

    @Test
    void updateCreatesAnotherOutboxEventAndSearchCatchesUpAfterDispatch() throws Exception {
        JsonNode created = createProduct("IPHONE-15", "iPhone 15", "apple", "phones", "999.00", List.of("flagship"));
        String productId = created.get("id").asText();
        outboxDispatcherService.dispatchPendingEvents();

        mockMvc.perform(put("/products/" + productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("IPHONE-15", "iPhone 15 Plus", "apple", "phones", "1099.00", List.of("flagship", "plus"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("iPhone 15 Plus"));

        mockMvc.perform(get("/search").param("q", "plus"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));

        outboxDispatcherService.dispatchPendingEvents();

        mockMvc.perform(get("/search").param("q", "plus"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("iPhone 15 Plus"));

        assertThat(outboxEventRepository.count()).isEqualTo(2);
    }

    private JsonNode createProduct(
            String sku,
            String name,
            String brand,
            String category,
            String price,
            List<String> tags
    ) throws Exception {
        String response = mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(sku, name, brand, category, price, tags)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private String productJson(
            String sku,
            String name,
            String brand,
            String category,
            String price,
            List<String> tags
    ) {
        return """
                {
                  "sku": "%s",
                  "name": "%s",
                  "description": "Flagship smartphone for search testing",
                  "brand": "%s",
                  "category": "%s",
                  "price": %s,
                  "currency": "USD",
                  "status": "ACTIVE",
                  "tags": %s
                }
                """.formatted(sku, name, brand, category, price, toJsonArray(tags));
    }

    private String toJsonArray(List<String> tags) {
        return tags.stream()
                .map(tag -> "\"" + tag + "\"")
                .collect(java.util.stream.Collectors.joining(", ", "[", "]"));
    }

    private void deleteSearchIndexes() throws Exception {
        try {
            restClient.performRequest(new Request("DELETE", "/products*"));
        } catch (ResponseException exception) {
            if (exception.getResponse().getStatusLine().getStatusCode() != 404) {
                throw exception;
            }
        }
    }
}
