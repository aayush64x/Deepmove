# Deepmove backend

Spring Boot 4.2 (Java 21) with PostgreSQL. Database schema is managed by Flyway
(`src/main/resources/db/migration`).

## Run

1. Start PostgreSQL. From the repo root: `docker compose up -d`
2. From this folder:

```
./gradlew bootRun
```

The API runs on http://localhost:8080. Check it with:

```
curl http://localhost:8080/api/health
```

## Test

```
./gradlew test
```

The tests use the same database as the app, so PostgreSQL must be running.

## Environment variables

| Variable      | Default                                     |
|---------------|---------------------------------------------|
| `DB_URL`      | `jdbc:postgresql://localhost:5432/deepmove` |
| `DB_USER`     | `deepmove`                                  |
| `DB_PASSWORD` | `deepmove`                                  |
