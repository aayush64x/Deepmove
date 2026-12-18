# Deepmove

A personal chess improvement app: imports your 10-minute Chess.com games,
analyzes them with Stockfish, and shows where your games turned.

## What you need

- Java 21 or newer
- Node 22 or newer
- Docker (for PostgreSQL)
- Stockfish (from Slice 2 on): `brew install stockfish`

## Run it

Open three terminals in this folder.

1. Database: `docker compose up -d`
2. Backend: `cd backend && ./mvnw spring-boot:run` (serves http://localhost:8080)
3. Frontend: `cd frontend && npm install && npm run dev`

Then open http://localhost:5173.

If something else already uses port 5432 (for example a Homebrew PostgreSQL),
stop it first, or the backend will connect to the wrong database.

## Layout

- `backend/` Spring Boot API (Maven)
- `frontend/` React + TypeScript (Vite)
- `docs/contracts/` the API contract for each slice
