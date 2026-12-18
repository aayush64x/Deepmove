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
- `POST /api/sync`, `GET /api/sync/status` (see `docs/contracts/slice-1-import.md`)
- `GET /api/games?page=0&size=50`, `GET /api/games/{id}` (see `docs/contracts/slice-1-import.md`)

## Import

`POST /api/sync` imports the latest 20 matching games on a background thread.
Only standard 10-minute games are imported; change `deepmove.import.rules` and
`deepmove.import.time-control` in `application.yml` to import other games.
PGNs are parsed with the [chessgame](https://github.com/wolfraam/chess-game) library.
Test fixtures with recorded Chess.com responses live in `src/test/resources/chesscom`.

## Environment variables

| Variable      | Default                                     |
|---------------|---------------------------------------------|
| `DB_URL`      | `jdbc:postgresql://localhost:5432/deepmove` |
| `DB_USER`     | `deepmove`                                  |
| `DB_PASSWORD` | `deepmove`                                  |

Chess.com settings live in `application.yml` under `deepmove.chesscom`
(`base-url`, `user-agent`).
