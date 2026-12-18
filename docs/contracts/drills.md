# Drills contract: Endgame and drill practice

The player plays set positions (basic mates, king and pawn endings, simple rook endings, converting
an extra piece) against Stockfish, with a goal: win, or hold the draw. See docs/PRD.md section 13.
No outside data: the positions are a small built-in set, and the engine is the existing pool.

## The drill set

`backend/src/main/resources/drills/drills.json`, in display order:

```json
{
  "id": "lucena",
  "title": "Lucena: build a bridge",
  "category": "rook-endings",
  "fen": "1K6/1P1k4/8/8/8/8/r7/2R5 w - - 0 1",
  "playerColor": "white",
  "goal": "win",
  "hint": "Check the black king away from the pawn first, then put your rook on the fourth rank..."
}
```

- `category`: `basic-mates`, `king-and-pawn`, `rook-endings` or `convert`.
- `playerColor` is always the side to move in `fen`: the player makes the first move.
- `goal`: `win` (checkmate the engine) or `draw` (do not lose: any draw, or a win).
- Every FEN is legal and its goal is right with best play; `DrillCatalogTest` checks the first and
  `DrillStockfishIntegrationTest` checks the second against Stockfish.

## GET /api/drills

```json
[
  {
    "id": "queen-mate",
    "title": "Queen and king mate",
    "category": "basic-mates",
    "fen": "8/8/8/4k3/8/8/8/3QK3 w - - 0 1",
    "playerColor": "white",
    "goal": "win",
    "hint": "Use the queen to shrink the king's box...",
    "bestResult": "success",
    "finishedSessions": 3
  }
]
```

- All drills, in the file's order.
- `bestResult`: `success` if any finished session reached the goal, `failed` if sessions finished but
  none reached it, `null` if no session of this drill has finished yet.
- `finishedSessions`: sessions of this drill that ended (unfinished ones, e.g. after "Restart", do
  not count).

## POST /api/drills/{drillId}/sessions

No body. `201`:

```json
{ "sessionId": 7, "drillId": "queen-mate", "fen": "8/8/8/4k3/8/8/8/3QK3 w - - 0 1",
  "playerColor": "white", "goal": "win" }
```

`404` `{ "error": "drill_not_found", ... }` for an unknown id.

## POST /api/drills/sessions/{sessionId}/moves

Request: `{ "uci": "d1d7" }`. Promotions end with the piece letter (`e7e8q`).

`200`:

```json
{
  "yourMove": { "uci": "d1d7", "san": "Qd7" },
  "reply": { "uci": "e5e4", "san": "Ke4" },
  "fen": "8/3Q4/8/8/4k3/8/8/4K3 w - - 2 2",
  "outcome": null,
  "goalSlipped": false
}
```

- The move is checked against the session's position (the drill's FEN plus every move so far).
- If the game is not over after the player's move, the engine replies: a search of at most depth 22
  or 800 ms, whichever comes first. `reply` is that move; `fen` is the position after it.
  If the player's move ended the game, `reply` is `null` and `fen` is the position after the move.
- `outcome` is `null` while the game goes on. Once the game is over:
  `{ "reason": "checkmate", "winner": "white", "result": "success" }`
  - `reason`: `checkmate`, `stalemate`, `threefold_repetition`, `fifty_moves` or
    `insufficient_material`. Repetition counts the session's own moves only.
  - `winner`: `white`, `black`, or `null` for a draw.
  - `result`: `success` when the goal was reached (goal `win`: the player won; goal `draw`: the
    player did not lose), otherwise `failed`.
- `goalSlipped`: `true` on the move where the goal went out of reach. The engine's search before its
  reply gives the eval of the position after the player's move, from the player's point of view:
  - goal `win` is in reach while the player has a mate, or at least +150 cp;
  - goal `draw` is in reach unless the engine has a mate, or the player is at -150 cp or worse.
  A session starts with the goal in reach (every drill is set up that way). `goalSlipped` is `true`
  only when the goal was in reach before this move and is not after it; it can happen again later
  if the player gets back into reach and slips once more. `false` when the player's move ended the
  game (there is no search then).

Errors:

- `400` `{ "error": "illegal_move", ... }`: not well formed or not legal in the session's position.
- `404` `{ "error": "drill_session_not_found", ... }`
- `409` `{ "error": "drill_session_over", "message": "This drill is over. Restart it to play again." }`
- `503` `engine_unavailable`, `engine_busy`, `engine_error`: same bodies as in practice.md. Nothing is
  stored: the player's move is not kept and can be played again.

## Storage (Flyway V8)

```sql
CREATE TABLE drill_sessions (
    id            bigserial PRIMARY KEY,
    drill_id      text NOT NULL,
    moves         text NOT NULL DEFAULT '',   -- UCI moves of both sides, space separated
    goal_in_reach boolean NOT NULL DEFAULT true,
    slipped       boolean NOT NULL DEFAULT false, -- the goal went out of reach at least once
    result        text,                       -- null while playing, then 'success' or 'failed'
    end_reason    text,                       -- the outcome's reason
    started_at    timestamptz NOT NULL DEFAULT now(),
    finished_at   timestamptz
);
```

`drill_id` is not a foreign key: the drills live in the resource file.

## Frontend

- `/drills` page in the nav: drill cards grouped by category, with the best result.
- `/drills/:drillId` play view: board (the player's pieces draggable, chess.js for legality),
  hint button, move list, result banner, "Restart" and "Next drill".
