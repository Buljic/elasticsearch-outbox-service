# Product Search Service

Product search service built with Spring Boot 4, PostgreSQL, Elasticsearch, Flyway, and Testcontainers.

## Why This Exists

This service models a common catalog-search architecture used in commerce, subscription, and inventory systems. PostgreSQL stores the canonical product data, while Elasticsearch serves search traffic that needs full-text matching, filters, facets, sorting, and fast pagination.

The search index is treated as a derived read model, not as the source of truth. Product writes are first committed to PostgreSQL, then indexed asynchronously through a transactional outbox. That keeps product writes reliable even when Elasticsearch is temporarily unavailable.

## Core Capabilities

- PostgreSQL as the system of record for product data
- Elasticsearch as a dedicated search index, not a second write target
- Transactional outbox to avoid the dual-write problem
- Typo-tolerant full-text search with fuzziness and field boosts
- Exact filters, faceted aggregations, sorting, and pagination
- Versioned Elasticsearch indices with alias swap for reindexing
- Integration-test setup with PostgreSQL and Elasticsearch containers

## Architecture

1. `POST /products` and `PUT /products/{id}` write canonical product data into PostgreSQL.
2. The same database transaction also writes an `outbox_event` row.
3. A scheduled dispatcher polls pending outbox rows with `FOR UPDATE SKIP LOCKED`.
4. The dispatcher loads the canonical product from PostgreSQL and upserts a search document into Elasticsearch.
5. `GET /products/{id}` reads from PostgreSQL.
6. `GET /search` reads from Elasticsearch only.

This intentionally creates eventual consistency between the write model and the search model. The canonical detail endpoint can reflect a write before the search endpoint catches up.

## Search Design

- Full-text fields:
  - `name` with strong boost
  - `brand.search` with medium boost
  - `description` with lower boost
- Exact match boost:
  - `sku` gets an explicit exact-match boost so SKU searches rank ahead of fuzzy text matches
- Filter fields:
  - `brand`, `category`, `status`, `tags`, `currency`
- Facets:
  - brand
  - category
- Sorts:
  - `relevance`
  - `price_asc`
  - `price_desc`
  - `createdAt_desc`
  - `updatedAt_desc`

## Reindex Strategy

- Search alias: `products-read`
- Concrete indices: `products-v{timestamp}`
- `POST /reindex` creates a fresh concrete index, bulk-loads products from PostgreSQL, refreshes it, and atomically swaps the alias
- Previous indices are intentionally left in place for manual rollback

## Main Endpoints

- `POST /products`
- `PUT /products/{id}`
- `GET /products/{id}`
- `GET /search?q=iphone&category=phones&brand=apple&minPrice=1000&maxPrice=2000&sort=price_asc&page=0&size=20`
- `POST /reindex`

## Local Run

Start dependencies:

```bash
docker compose up --build
```

Or run only the infrastructure and start the app from Maven:

```bash
docker compose up postgres elasticsearch
mvn spring-boot:run
```

## Tests

- `OutboxDispatcherServiceTest` verifies retry/backoff behavior on indexing failure
- `ProductSearchIntegrationTest` uses Testcontainers for PostgreSQL and Elasticsearch
- The integration test class is configured to skip automatically when Docker is not available on the machine

Run tests:

```bash
mvn test
```

Build without tests:

```bash
mvn -DskipTests package
```
