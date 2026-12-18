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

The tests delete rows, so they use their own database, `deepmove_test`, on the same
PostgreSQL (`pom.xml` sets `spring.datasource.url` for them). PostgreSQL must be running.
Docker creates `deepmove_test` when its data volume is new. If your volume is older, create it once:

```
docker compose exec postgres createdb -U deepmove deepmove_test
```

They never call Chess.com: `ChessComClient` is replaced by a mock (or by
`MockRestServiceServer` in `ChessComClientTest`).

The tests also never use Stockfish or the background analysis worker (`pom.xml` sets
`deepmove.engine.path` to a missing binary and `deepmove.analysis.worker-enabled=false` for them),
except `StockfishIntegrationTest`: it analyses one short game at depth 8 with the real Stockfish
and is skipped when no `stockfish` binary is found on `PATH`, in `/usr/games`, `/opt/homebrew/bin`
or `/usr/local/bin`.

## Endpoints

- `GET /api/health`
- `GET /api/profile`, `PUT /api/profile` (see `docs/contracts/slice-1.md`)
- `POST /api/sync`, `GET /api/sync/status` (see `docs/contracts/slice-1-import.md`, mode
  `"incremental"` in `docs/contracts/slice-3.md`)
- `GET /api/games?page=0&size=50`, `GET /api/games/{id}` (see `docs/contracts/slice-1-import.md`,
  analysis fields in `docs/contracts/slice-2.md`)
- `POST /api/games/{id}/analysis`, `POST /api/analysis/queue-unanalyzed`, `GET /api/analysis/status`,
  `POST /api/analysis/reclassify` (see `docs/contracts/slice-2.md`)
- `GET /api/summary` (see `docs/contracts/slice-3.md`)

## Import

`POST /api/sync` imports games on a background thread. Two modes:

- `"latest20"` (the default): the latest 20 matching games, walking back from the newest month.
- `"incremental"`: fetches only the newest month already fetched and any newer months, and imports
  every matching game in them (no limit). Each month is asked for with the `ETag` / `Last-Modified`
  Chess.com sent last time (`If-None-Match` / `If-Modified-Since`); a `304` means nothing changed.
  Before any month was fetched it works like `"latest20"`.

Both modes store each fetched month's headers and fetch time in `sync_state` (one row per archive URL).
Only standard 10-minute games are imported; change `deepmove.import.rules` and
`deepmove.import.time-control` in `application.yml` to import other games.
With `deepmove.import.auto-analyze: true` (the default) every game a sync added is queued for analysis
right away. Without Stockfish this is skipped with one log line and the games stay `not_analyzed`.
PGNs are parsed with the [chessgame](https://github.com/wolfraam/chess-game) library.
Test fixtures with recorded Chess.com responses live in `src/test/resources/chesscom`.

## Engine analysis

Install Stockfish first: `brew install stockfish` (macOS) or `apt install stockfish` (Debian/Ubuntu,
installs to `/usr/games/stockfish`, so set `deepmove.engine.path` to that full path if `/usr/games`
is not on your `PATH`). Without Stockfish the app still starts; the analysis endpoints answer `503`
and try to start Stockfish again on every request, so no restart is needed after installing it.

How it works:

- `engine/UciEngine` runs one Stockfish process and talks UCI to it. `EnginePool` keeps
  `deepmove.engine.pool-size` of them.
- `analysis/AnalysisQueue` stores jobs in `analysis_jobs`. `AnalysisWorker` checks the queue every
  second and starts a job whenever an engine is free. A job is tried 3 times before the game is marked
  `failed`. Jobs that were running when the backend stopped are queued again at startup.
- `analysis/GameAnalyzer` evaluates every position of a game and saves each eval right away in
  `position_evals`, so an interrupted job continues where it stopped.
- `classification/MoveClassifier` turns the evals into labels (`move_analyses`). It is a plain class
  with no database access; the rules are in `docs/contracts/slice-2.md`.

Conventions worth knowing when reading the code or the tables:

- Position k is the position after k plies; position 0 is the start position. Move k is played from
  position k-1 and leads to position k.
- Stored evals are from White's point of view (Stockfish reports them from the side to move; we flip
  them when Black is to move). `mate = 0` means the side to move is checkmated.
- Win percentages in `move_analyses` are from the point of view of the player who moved.

Changing settings:

- Engine settings (`deepmove.engine` in `application.yml`): games are only analyzed again with the new
  settings when you ask for it; their old analysis stays visible until then.
- Classifier thresholds (`deepmove.classifier`): bump `version`, restart, then call
  `POST /api/analysis/reclassify`. Labels are recomputed from the stored evals without the engine.

Measured with Stockfish 16 on a Linux box, 1 thread: depth 18 takes about 0.3 to 0.9 seconds
per position (a 13-ply game took 5 seconds), so a 40-move game (80 plies) takes about a minute.
Any setting can also be given as an environment variable, e.g. `DEEPMOVE_ENGINE_PATH=/usr/games/stockfish`.

## Summary

`GET /api/summary` (`summary/SummaryService`) adds up the player's record, mistake rates over all
analyzed games and the 10 most recently played ones, the 10 biggest blunders and the rating history.
Like the games list it reads only each game's current analysis (its analysis config and the current
classifier version) and only the player's own moves. A game whose labels are from an older classifier
version counts as not analyzed until `POST /api/analysis/reclassify` has run.
`averageWinLossPerMove` is the total win loss divided by the number of moves (longer games weigh more);
the other rates are per game. Values are rounded half up to one decimal.

## Environment variables

| Variable      | Default                                     |
|---------------|---------------------------------------------|
| `DB_URL`      | `jdbc:postgresql://localhost:5432/deepmove` |
| `DB_USER`     | `deepmove`                                  |
| `DB_PASSWORD` | `deepmove`                                  |

Chess.com settings live in `application.yml` under `deepmove.chesscom`
(`base-url`, `user-agent`).
