# Deepmove

A personal chess improvement app: imports your 10-minute Chess.com games,
analyzes them with Stockfish, and shows where your games turned.

## Run it (everyday use)

You only need Docker Desktop. From this folder:

```
docker compose up -d --build
```

Then open http://localhost:8088.

This starts PostgreSQL, the backend (with Stockfish 19 inside), the web page and a daily backup.
They all restart by themselves whenever Docker Desktop starts. To have it always on, turn on
Docker Desktop > Settings > General > "Start Docker Desktop when you sign in to your computer".

- Update: `git pull`, then the same `docker compose up -d --build`.
- Stop: `docker compose stop` (your data stays). Start again with `docker compose up -d`.
- Backups: once a day into `~/deepmove-backups` (the newest 7 `deepmove-*.dump` files are kept).
  Restore one: `docker compose stop backend`, then
  `docker compose exec -T postgres pg_restore -U deepmove -d deepmove --clean --if-exists < ~/deepmove-backups/FILE.dump`,
  then `docker compose start backend`.

## Develop

For coding you also need Java 21, Node 22 and `brew install stockfish`.
Stop the app's backend and web first, so only your dev backend works on the database:

1. `docker compose stop backend web` (PostgreSQL keeps running on localhost:5432)
2. Backend: `cd backend && ./mvnw spring-boot:run` (serves http://localhost:8080)
3. Frontend: `cd frontend && npm install && npm run dev`, then open http://localhost:5173

When you are done, `docker compose up -d --build` brings the app back with your changes.

If something else already uses port 5432 (for example a Homebrew PostgreSQL),
stop it first, or the backend will connect to the wrong database.

## Layout

- `backend/` Spring Boot API (Maven)
- `frontend/` React + TypeScript (Vite)
- `docs/contracts/` the API contract for each slice
- `docker-compose.yml` runs everything; `docker/backup.sh` is the daily backup
