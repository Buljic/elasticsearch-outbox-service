# Product Search Service

I built this service because most catalog apps eventually hit the same wall: product data lives in a relational database, but search traffic wants full-text matching, filters, facets and fast pagination. Writing all of that with SQL LIKE queries turns ugly fast, so you add Elasticsearch as a derived read model. That part is easy. The hard part is keeping the two in sync without making every write depend on the search engine being up.

My answer here is PostgreSQL as the system of record and Elasticsearch as the search view. Product writes go to Postgres first, and in the same transaction the app inserts a row into an outbox table. A scheduled dispatcher polls those rows, loads the product, and upserts it into Elasticsearch. Because the write path never touches Elasticsearch, a temporary outage on the search side cannot break product creation or updates. The tradeoff is intentional: search is eventually consistent, so GET /products/{id} can show a change before GET /search reflects it.

The API is small. POST /products and PUT /products/{id} write canonical product data to PostgreSQL. GET /products/{id} reads it back. GET /search runs the search with q, category, brand, status, tags, minPrice, maxPrice, sort, page and size. POST /reindex rebuilds the search index from Postgres and swaps the alias.

The search query combines full-text matching with fuzziness and per-field boosts: name is strongest, brand.search is medium, description is lower, and exact SKU matches get an explicit boost so a SKU search ranks ahead of fuzzy text hits. Brand, category, status, tags and currency work as exact filters; brand and category come back as facets; sorting covers relevance, price ascending and descending, and created or updated timestamps.

Reindexing creates fresh indices named products-v{timestamp} behind the products-read alias. POST /reindex bulk-loads all products into the new index, refreshes it, then atomically moves the alias. The old indices stay in place so the alias can be pointed back manually if something looks wrong.

The outbox dispatcher polls with SELECT ... FOR UPDATE SKIP LOCKED so multiple instances do not grab the same rows. Failures retry with exponential backoff: 2 seconds base, capped at 2 minutes, up to 10 retries. After that the event is marked FAILED with the last error and stays in the table.

The code is Java 25 under the package root ba.unze.imad.productsearch, built with Spring Boot 4.0.3. PostgreSQL 18.2 and Elasticsearch 8.19.0 are wired up through docker-compose.yml. Run the whole stack with docker compose up --build, or run only postgres and elasticsearch and start the app with mvn spring-boot:run. Tests use mvn test: the outbox retry and backoff behavior is covered by a unit test that passes, and the full write, index, search and reindex flow is covered by an integration test that spins up PostgreSQL 18.2 and Elasticsearch 8.19.0 via Testcontainers. The integration test skips automatically when Docker is not available.

## What is not done

There is no dead-letter queue and no manual replay endpoint, so permanently failed events are only visible in the database. Authentication and authorization are missing, and actuator is exposed only with health, info and metrics. Elasticsearch is configured as a single node in tests and docker-compose; multi-node cluster settings were not touched.
