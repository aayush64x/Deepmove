# Deepmove backend

Spring Boot 4.2 (Java 21) with PostgreSQL. Database schema is managed by Flyway
(`src/main/resources/db/migration`).

## Run

1. Start PostgreSQL. From the repo root: `docker compose up -d`
2. From this folder:

```
./mvnw spring-boot:run
```

The API runs on http://localhost:8080. Check it with:

```
curl http://localhost:8080/api/health
```

## Test

```
./mvnw test
```

The tests use the same database as the app, so PostgreSQL must be running.
They never call Chess.com: `ChessComClient` is replaced by a mock (or by
`MockRestServiceServer` in `ChessComClientTest`).

## Endpoints

- `GET /api/health`
- `GET /api/profile`, `PUT /api/profile` (see `docs/contracts/slice-1.md`)

## Environment variables

| Variable      | Default                                     |
|---------------|---------------------------------------------|
| `DB_URL`      | `jdbc:postgresql://localhost:5432/deepmove` |
| `DB_USER`     | `deepmove`                                  |
| `DB_PASSWORD` | `deepmove`                                  |

Chess.com settings live in `application.yml` under `deepmove.chesscom`
(`base-url`, `user-agent`).
