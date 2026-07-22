# Product Search Service

The idea for this service came from a pretty common problem in catalog-style apps: the product data lives in a relational database, but search traffic wants full-text matching, filters, facets and fast pagination, and doing that with SQL LIKE queries gets ugly quickly. So you add a search engine next to the database, and then the real question starts, which is how you keep the two in sync without breaking writes when the search engine is down.

My setup here is PostgreSQL as the system of record and Elasticsearch as a derived read model. Product writes go to Postgres first, and in the same transaction the app writes a row into an outbox table. A scheduled dispatcher polls those outbox rows, loads the product, and upserts it into Elasticsearch. The write path never depends on Elasticsearch being up, which removes the classic dual-write problem where a partial failure leaves the two systems out of sync. The tradeoff is eventual consistency by design, the detail endpoint can reflect a write before the search endpoint catches up.

None of this is new on its own, the transactional outbox is a documented pattern and versioned index alias swaps are standard Elasticsearch practice. What I wanted was the whole flow working end to end with real integration tests, and honestly most of the effort went into that part.

## What the service does

- POST /products and PUT /products/{id} write canonical product data to PostgreSQL.
- GET /products/{id} reads it back from PostgreSQL.
- GET /search runs the search with q, category, brand, minPrice, maxPrice, sort, page and size parameters.
- POST /reindex rebuilds the search index from PostgreSQL and swaps the alias.

The search itself does full-text matching with fuzziness and per-field boosts (name strongest, brand.search medium, description lower), plus an explicit boost for exact SKU matches so a SKU search ranks ahead of fuzzy text hits. Brand, category, status, tags and currency work as exact filters, brand and category come back as facets, and sorting covers relevance, price both directions, and created/updated timestamps.

Reindexing creates fresh indices named products-v{timestamp} behind a products-read alias. POST /reindex bulk-loads products into the new index, refreshes it and atomically moves the alias. The previous indices are intentionally left in place so the alias can be pointed back manually if something looks wrong.

The outbox dispatcher polls with SELECT ... FOR UPDATE SKIP LOCKED so parallel instances do not pick up the same rows, and failures retry with exponential backoff, 2 seconds base, capped at 2 minutes, 10 retries max. After that the event is marked failed with the last error and stays in the table.

## What is not done yet

- There is no dead-letter queue and no manual replay endpoint, permanently failed events are only visible in the database.
- No authentication or authorization anywhere, actuator is exposed with health, info and metrics only.
- Elasticsearch runs as a single node in the tests and the compose file, no multi-node cluster settings were touched.

## Running and testing

Start everything with docker compose:

```bash
docker compose up --build
```

Or run only the infrastructure and start the app from Maven:

```bash
docker compose up postgres elasticsearch
mvn spring-boot:run
```

The app is Spring Boot 4.0.3 on Java 25. Tests are mvn test, with the outbox retry/backoff behavior covered by a unit test and the full write, index, search, reindex flow covered by an integration test that spins up PostgreSQL 18 and Elasticsearch 8.19 via Testcontainers. The integration class skips automatically when Docker is not available on the machine.
