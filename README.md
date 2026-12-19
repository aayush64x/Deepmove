# Deepmove

A free chess improvement app for anyone who plays on Chess.com. It imports your games,
analyzes every move with Stockfish, finds the mistakes you keep making, and turns them into
practice positions, drills and a short training plan for each day. No Chess.com subscription
and no account needed: it runs on your own computer and your games stay there.

## Run it (everyday use)

You only need [Docker Desktop](https://www.docker.com/products/docker-desktop/) (Mac, Windows or
Linux) and this folder (`git clone https://github.com/aayush64x/Deepmove.git`). From this folder:

```
docker compose up -d --build
```

Then open http://localhost:8088, enter your Chess.com username, pick the kinds of games to
import (bullet, blitz, rapid, daily) and, if you like, a rating goal. Then import your games.
The first analysis takes a few minutes; every later import is analyzed as it arrives.

Several people can use the same copy: each Chess.com username keeps its own games and settings.
Switch on the account page. There are no passwords, so only share it with people you trust.

This starts PostgreSQL, the backend (with Stockfish 19 inside), the web page and a daily backup.
They all restart by themselves whenever Docker Desktop starts. To have it always on, turn on
Docker Desktop > Settings > General > "Start Docker Desktop when you sign in to your computer".

- Update: `git pull`, then the same `docker compose up -d --build`.
- Stop: `docker compose stop` (your data stays). Start again with `docker compose up -d`.
- Backups: once a day into the `deepmove-backups` folder in your home folder (the newest 7 `deepmove-*.dump` files are kept).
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
