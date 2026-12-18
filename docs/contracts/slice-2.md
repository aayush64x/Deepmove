# Slice 2 contract: Engine analysis and mistakes

## Engine settings (`application.yml`, `deepmove.engine`)

| Key | Default | Meaning |
| --- | --- | --- |
| `path` | `stockfish` | Binary name or full path |
| `depth` | `18` | Search depth per position |
| `move-time-cap-ms` | `10000` | Safety cap per position |
| `threads` | `1` | Stockfish `Threads` per process |
| `hash-mb` | `128` | Stockfish `Hash` per process |
| `pool-size` | `2` | Number of Stockfish processes |

Classifier settings (`deepmove.classifier`): `version: 1`, `inaccuracy: 5`, `mistake: 10`, `blunder: 20`
(win-percentage points lost), `decided: 97`.

If the Stockfish binary cannot be started, every analysis endpoint below except status answers
`503` `{ "error": "engine_unavailable", "message": "Stockfish was not found. Install it with: brew install stockfish" }`.

## POST /api/games/{id}/analysis

Queues one game. `202` `{ "gameId": 12, "analysisStatus": "queued" }`.
`409` `{ "error": "analysis_pending", ... }` if it is already queued or analyzing.
An already analyzed game is analyzed again only if the engine settings changed; otherwise `200` with `"analyzed"`.

## POST /api/analysis/queue-unanalyzed

Queues every game whose status is `not_analyzed` or `failed`. `202` `{ "queued": 18 }`.

## POST /api/analysis/cancel

Cancels every queued game and stops the game being analyzed after the position it is on.
Those games go back to `not_analyzed`; position evals already stored are kept, so analyzing them
later resumes where it stopped. Analyzed games are not touched. Their jobs get the status `cancelled`.
`200` `{ "cancelled": 14 }` (number of games). Works without the engine (never `503`).

## GET /api/analysis/status

```json
{
  "engineAvailable": true,
  "engineName": "Stockfish 17.1",
  "queued": 17,
  "failed": 0,
  "running": [ { "gameId": 12, "pliesDone": 31, "pliesTotal": 57 } ]
}
```

## POST /api/analysis/reclassify

Recomputes labels for all analyzed games from stored evals with the current classifier settings.
`200` `{ "movesRelabelled": 1140 }`. Never runs the engine.

## Changes to GET /api/games

`analysisStatus` is now real: `not_analyzed`, `queued`, `analyzing`, `analyzed`, `failed`.
Each list item gains `playerMistakes`, `null` until analyzed:

```json
"playerMistakes": { "inaccuracies": 3, "mistakes": 2, "blunders": 1 }
```

Counts only the player's moves.

## Changes to GET /api/games/{id}

Top level gains `initialEval` (eval of the start position, or `null` before analysis).
Each ply gains `analysis`, `null` until analyzed:

```json
{
  "ply": 14,
  "color": "white",
  "san": "Bc4",
  "uci": "f1c4",
  "fenAfter": "...",
  "clockMs": 512300,
  "analysis": {
    "evalAfter": { "cp": -210, "mate": null },
    "bestUci": "g1f3",
    "bestSan": "Nf3",
    "bestLine": ["Nf3", "Nc6", "O-O"],
    "winBefore": 62.1,
    "winAfter": 31.4,
    "winLoss": 30.7,
    "label": "blunder",
    "flags": []
  }
}
```

- `evalAfter` / `initialEval`: White's point of view. Exactly one of `cp` and `mate` is set. `mate: 3` means White mates in 3, `mate: -2` means Black mates in 2. In a checkmate position `mate` is `0`, and `cp` is null; the UI treats it as decided for the side that delivered mate.
- `bestUci`, `bestSan`, `bestLine`: the engine's choice in the position BEFORE this ply (what should have been played instead). `bestLine` is up to 6 moves of the principal variation in SAN, starting with `bestSan`.
- `winBefore`, `winAfter`, `winLoss`: from the mover's point of view, 0 to 100, one decimal.
- `label`: `best`, `good`, `inaccuracy`, `mistake`, `blunder`.
- `flags`: any of `missed_mate`, `missed_win`.

## Classification rules

1. Win% from centipawns (mover's view): `50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)`. Mate for the mover = 100, mate against = 0. Clamp cp to ±1000 first.
2. `winLoss = max(0, winBefore - winAfter)`. If the played move equals `bestUci`, `winLoss = 0`.
3. Label: `best` if winLoss is 0 or played = best; `good` < inaccuracy; `inaccuracy` < mistake; `mistake` < blunder; else `blunder`.
4. Any move that turns a forced mate for the mover into a forced mate against the mover is a blunder.
5. If winBefore and winAfter are both above `decided` (or both below 100 - `decided`), the label is at most `inaccuracy`.
6. `missed_mate`: the position before had a forced mate for the mover and the position after does not.
7. `missed_win`: the opponent's previous move was a `mistake` or `blunder`, and this move gives back at least half of what that move lost (winLoss of this move >= 0.5 * winLoss of the previous move, and this move is at least an `inaccuracy`).
