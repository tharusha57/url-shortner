# URL Shortener

A runnable Spring Boot URL shortener using Java 21, PostgreSQL, Flyway, JDBC, and Redis.

## Implemented behavior

- `POST /api/v1/urls` creates a short URL.
- The same exact submitted URL returns its existing short code.
- Short codes are eight Base62 characters derived deterministically from SHA-256.
- A PostgreSQL primary key guarantees short-code uniqueness.
- Collision attempts deterministically change the hash input and try another candidate.
- PostgreSQL transaction-scoped advisory locks serialize concurrent creation of the same URL across app instances.
- `GET /{shortCode}` resolves the destination and returns HTTP 301.
- Redis caches `shortCode -> originalUrl`; PostgreSQL remains the source of truth.
- Redis failures degrade to database reads rather than failing redirects.
- Only absolute HTTP and HTTPS URLs are accepted.
- Flyway creates the database schema.

## Requirements

- Java 21
- Maven 3.9+
- Docker Desktop (or Docker Engine)

## Run locally

Start PostgreSQL and Redis:

```bash
docker compose up -d
```

Run the tests:

```bash
mvn test
```

Start the application:

```bash
mvn spring-boot:run
```

The application listens on `http://localhost:8080`.

## Create a short URL

```bash
curl -i -X POST http://localhost:8080/api/v1/urls \
  -H 'Content-Type: application/json' \
  -d '{"url":"https://example.com/products/a-very-long-product-path"}'
```

A new mapping returns `201 Created`. Re-submitting the exact same URL returns `200 OK` with the existing short code.

Example response:

```json
{
  "shortCode": "aB12xYz9",
  "shortUrl": "http://localhost:8080/aB12xYz9",
  "originalUrl": "https://example.com/products/a-very-long-product-path",
  "created": true
}
```

The short code in the example is illustrative; the application generates the actual value.

## Follow a short URL

```bash
curl -i http://localhost:8080/aB12xYz9
```

The application responds with `301 Moved Permanently` and a `Location` header. Use `curl -i` without `-L` to inspect the redirect rather than following it.

## Configuration

Environment variables can override the local defaults:

| Variable | Default | Purpose |
|---|---|---|
| `SERVER_PORT` | `8080` | HTTP port |
| `DB_URL` | `jdbc:postgresql://localhost:5432/url_shortener` | PostgreSQL JDBC URL |
| `DB_USERNAME` | `postgres` | Database username |
| `DB_PASSWORD` | `postgres` | Database password |
| `REDIS_HOST` | `localhost` | Redis host |
| `REDIS_PORT` | `6379` | Redis port |
| `APP_BASE_URL` | `http://localhost:8080` | Public base URL returned to clients |
| `CACHE_TTL_SECONDS` | `86400` | Redis entry TTL |

## Important design notes

### Why the URL hash index is not unique

The table stores a fixed-size SHA-256 digest and indexes it, but does not make the digest unique. The application compares the full URL string after finding matching digests. This avoids indexing a potentially long `TEXT` value and avoids treating a theoretical digest collision as proof that two URLs are identical.

A transaction-scoped PostgreSQL advisory lock derived from the URL digest serializes creation attempts for the same URL. If two different URLs happen to share the 64-bit lock key, they are merely serialized; the full URL comparison still distinguishes them.

### Why PostgreSQL JDBC instead of JPA

The implementation uses `JdbcTemplate` for explicit PostgreSQL `ON CONFLICT ... DO NOTHING RETURNING` behavior and transaction-scoped advisory locks. These are useful database-specific operations for making duplicate creation and short-code collision handling safe under concurrency.

### Hash-based short-code limitations

Eight Base62 characters provide `62^8` possible codes. Hash truncation can still collide, so the application retries with a deterministic counter and relies on the database primary key as the final uniqueness guarantee. The number of retries is bounded.

The assignment of a code after a collision can depend on which colliding URL is inserted first. Once a URL has a mapping, repeated submissions return that stored mapping.

### HTTP 301

A 301 is a permanent redirect and browsers or intermediary caches may remember it. This is what the current exercise requires. If destination changes or accurate per-request analytics become requirements, revisit whether 302/307 is more appropriate.

### Scope intentionally left out

- Custom aliases
- Expiration
- Click analytics
- Authentication and abuse prevention
- URL canonicalization
- Database sharding and read replicas
