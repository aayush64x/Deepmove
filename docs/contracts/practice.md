# Practice contract: Retry mistakes

The player replays the position before one of their own mistakes or blunders and tries to find a
better move. Uses only the stored analysis and the existing Stockfish pool.

## GET /api/practice/positions?limit=20

`limit` defaults to 20, at most 100.

```json
[
  {
    "gameId": 12,
    "ply": 23,
    "fenBefore": "r1bqkbnr/...",
    "playerColor": "white",
    "playedSan": "Qxb7",
    "label": "blunder",
    "winLoss": 41.3,
    "bestSan": "Nf3",
    "playedAt": "2026-12-17T18:42:10Z",
    "opponentUsername": "someone"
  }
]
```

- The player's own moves labelled `mistake` or `blunder`, from analyzed games (the game's current
  analysis config and the current classifier version, as in `GET /api/summary`).
- Newest games first; within a game, in ply order.
- `fenBefore` is the position the player moved from (`moves.fen_before`).
- `bestSan` is the engine's move in that position. `bestUci` is NOT sent, so the list does not give
  the answer away to anyone reading the network tab; the check endpoint reveals it.
- Moves whose position has no stored best move are left out.
- Empty list when nothing is analyzed yet.

## POST /api/practice/check

Request: `{ "gameId": 12, "ply": 23, "uci": "g1f3" }`. Promotions end with the piece letter
(`e7e8q`).

`200`:

```json
{
  "result": "good",
  "yourSan": "Nc3",
  "bestSan": "Nf3",
  "bestUci": "g1f3",
  "bestLine": ["Nf3", "Nc6", "O-O"],
  "winLoss": 2.4
}
```

- `result`:
  - `best`: `uci` equals the stored best move. `winLoss` is `0`. The engine is not run.
  - `good`: the try loses less than the classifier's `inaccuracy` threshold (win % points)
    compared with the best move.
  - `miss`: anything else.
- How a try that is not the best move is judged: the position after the try is analysed with the
  engine pool at depth 14. `winLoss = max(0, winBefore - winAfter)`, both from the player's point of
  view and with the classifier's win % formula; `winBefore` comes from the stored eval of the
  position before (the same one the game review uses), `winAfter` from the new analysis. One decimal.
- `bestLine`: the stored principal variation in SAN, starting with `bestSan` (up to 6 moves).
- `yourSan`: the try in SAN.

Errors:

- `400` `{ "error": "illegal_move", ... }`: `uci` is not a legal move in that position (or is not
  well formed).
- `404` `{ "error": "practice_position_not_found", ... }`: no such game or ply, or that move is not
  one of the player's analyzed mistakes or blunders.
- `503` `{ "error": "engine_unavailable", ... }`: Stockfish cannot be started (same body as in
  Slice 2).
- `503` `{ "error": "engine_busy", "message": "The engine is busy analyzing games. Try again in a moment." }`:
  no engine became free within 15 seconds (all of them are analyzing games).
- `503` `{ "error": "engine_error", "message": "Stockfish stopped while checking your move. Please try again." }`:
  Stockfish crashed or timed out during the check. The engine restarts itself; nothing is stored.

Every successful check is stored.

## Storage (Flyway V6)

```sql
CREATE TABLE practice_attempts (
    id         bigserial PRIMARY KEY,
    game_id    bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    ply        int NOT NULL,
    uci        text NOT NULL,
    result     text NOT NULL,      -- 'best', 'good' or 'miss'
    created_at timestamptz NOT NULL DEFAULT now()
);
```

Nothing reads it yet; it is kept for spaced repetition later.

## Frontend

- `/practice` page in the nav.
- Review deep link `/games/:id?ply=N` (Slice 3) opens the mistake in its game.
