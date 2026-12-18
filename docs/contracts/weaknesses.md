# Weaknesses contract: tactical motifs and the weakness profile

Which kinds of mistakes the player keeps making (PRD 3.4 and 3.5). Each of the player's mistakes and
blunders is checked for a few tactical patterns, from the stored positions and the engine lines saved
by the analysis. No new engine runs and no LLM: the same data always gives the same findings.

## Motifs

| id               | Name on screen           | Found when (in the player's move that was a mistake or blunder)                                   |
|------------------|--------------------------|----------------------------------------------------------------------------------------------------|
| `hanging_piece`  | Leaving pieces hanging   | The opponent's best reply captures one of the player's pieces (knight or more) and the player ends up at least 2 points down. |
| `allowed_fork`   | Walking into forks       | The opponent's best reply moves a piece that then attacks two or more of the player's pieces, and the player ends up at least 2 points down. |
| `missed_fork`    | Missing forks            | The player's best move was such a fork, and its line wins at least 2 points.                       |
| `missed_capture` | Missing free material    | The player's best move captured a piece (knight or more) that was undefended or worth more than the capturer, and its line wins at least 2 points. |
| `allowed_mate`   | Allowing checkmate       | After the move the opponent has a forced mate, and before it they did not.                         |
| `missed_mate`    | Missing checkmate        | The player had a forced mate before the move and not after it (the `missed_mate` flag).            |
| `allowed_pin`    | Walking into pins        | The opponent's best reply pins one of the player's pieces to the king or queen. Always `possible`. |

Definitions shared by all motifs:

- Values: pawn 1, knight 3, bishop 3, rook 5, queen 9, king counts as a fork target but has no value.
- Material balance = player's material minus the opponent's.
- "Ends up N points down / wins N points": the balance is compared between the position before the
  player's move and the position along the engine line right after the losing side's answer (their
  second answer if the line is long enough, so a recapture counts), looking at most 4 plies ahead.
- The opponent's best reply and its line are `position_evals.pv` of the position after the player's
  move; the player's best move and its line are `pv` of the position before it.
- Fork target: a knight or more, or the king, that is either undefended or worth more than the forking
  piece.
- Attacks are counted on the board as it stands (a pinned defender still counts as a defender).

Confidence (`confirmed` or `possible`), per finding:

- `hanging_piece`: `confirmed` when the captured piece was undefended or worth more than the capturer,
  otherwise `possible`.
- `allowed_fork`, `missed_fork`, `missed_capture`: `confirmed`.
- `allowed_mate`, `missed_mate`: `confirmed` for mate in 3 or fewer, otherwise `possible` (a long
  engine mate is not something a player can be expected to see).
- `allowed_pin`: always `possible`.

One move can have several motifs. To avoid counting the same idea twice:

- `allowed_fork` wins over `hanging_piece` for the same reply, and `missed_fork` over `missed_capture`.
- A move with `allowed_mate` gets no `hanging_piece`, `allowed_fork` or `allowed_pin` (the material
  lost on the way to mate does not matter); one with `missed_mate` gets no `missed_fork` or
  `missed_capture`.
- No `missed_capture` when the played move captured on the same square (the piece was taken, just
  with another piece).
- A pin to the queen counts only when the pinner is a bishop or rook (a queen "pinning" to the queen
  only offers a trade).

Only the player's own moves labelled `mistake` or `blunder` are checked, in the game's current
analysis (the game's analysis config and the current classifier version, as in `GET /api/summary`).

## When detection runs

- At the end of every analysis, right after the moves are labelled.
- After `POST /api/analysis/reclassify` (labels may have changed).
- When the backend starts, for analyzed games not yet scanned with the current detector version.
- `POST /api/weaknesses/scan`: rescans every analyzed game. Works without Stockfish.
  `200` `{ "gamesScanned": 20, "findings": 37 }`.

Each scan of a game replaces that game's findings for the same config, classifier version and
detector version. `DETECTOR_VERSION` (in code) is bumped when the rules change; old rows are kept but
not read.

## GET /api/weaknesses

```json
{
  "detectorVersion": 1,
  "gamesAnalyzed": 20,
  "gamesScanned": 20,
  "recentGames": 10,
  "motifs": [
    {
      "motif": "hanging_piece",
      "status": "recurring",
      "occurrences": 7,
      "confirmed": 6,
      "possible": 1,
      "confidence": "confirmed",
      "games": 5,
      "ratePerGame": 0.35,
      "recentRatePerGame": 0.2,
      "olderRatePerGame": 0.5,
      "trend": "improving",
      "averageWinLoss": 31.2,
      "firstSeen": "2026-11-02T19:10:00Z",
      "lastSeen": "2026-12-17T18:42:10Z",
      "examples": [
        {
          "gameId": 12,
          "ply": 23,
          "moveNumber": 12,
          "color": "white",
          "san": "Nd5",
          "label": "blunder",
          "confidence": "confirmed",
          "detail": "Bxd5 wins your knight on d5",
          "playedAt": "2026-12-17T18:42:10Z",
          "opponentUsername": "someone"
        }
      ]
    }
  ]
}
```

- `gamesAnalyzed`: games with a current analysis. `gamesScanned`: those also scanned with the current
  detector version. All numbers below come from scanned games only.
- `recentGames`: the size of the "recent" window: the 10 most recently played scanned games (fewer if
  there are fewer).
- `motifs`: always all seven motifs. Order: `recurring` first, then `too_early`, then `not_seen`;
  within a group, most occurrences first, then by the table order above.
- `status`:
  - `recurring`: at least 3 occurrences in at least 2 different games;
  - `too_early`: 1 or more occurrences, but fewer than that (the PRD: never label the player from a
    couple of mistakes);
  - `not_seen`: none.
- `occurrences` = findings; `confirmed` + `possible` = `occurrences`; `games` = games with at least one.
- `confidence`: `confirmed` when at least half of the findings are confirmed, else `possible`; `null`
  when `not_seen`.
- Rates are findings per scanned game, rounded to 2 decimals: `ratePerGame` over all scanned games,
  `recentRatePerGame` over the recent window, `olderRatePerGame` over the scanned games before it
  (`null` when there are none). Playing more games does not make a rate grow by itself.
- `trend` (only for `recurring`, else `null`; also `null` when fewer than 5 older games):
  - `new`: no occurrence in the older games;
  - `improving`: recent rate at most 2/3 of the older rate, and at least 0.1 lower;
  - `worsening`: recent rate at least 1.5 × the older rate, and at least 0.1 higher;
  - `steady`: anything else.
- `averageWinLoss`: average win % lost by the moves with this motif (severity), one decimal; `null`
  when `not_seen`.
- `firstSeen`, `lastSeen`: `played_at` of the first and last game with this motif; `null` when
  `not_seen`.
- `examples`: up to 5 findings, newest game first, then by ply. `moveNumber` = (ply + 1) / 2 rounded
  down; `san` is the player's move; `label` its move label.

Empty database: zeros, `gamesScanned` 0, all seven motifs `not_seen` with empty `examples`.

## Additions to other endpoints

- `GET /api/games/{id}`: each ply's `analysis` gains `motifs`: a list of
  `{ "motif": "hanging_piece", "confidence": "confirmed", "detail": "Bxd5 wins your knight on d5" }`,
  empty when there are none (always empty for the opponent's moves).
- `GET /api/practice/positions`: each position gains the same `motifs` list. New optional query
  parameter `motif` (one of the ids above) keeps only positions with that motif. An unknown id gives
  `400` `{ "error": "unknown_motif", ... }`.

## Storage (Flyway V9)

```sql
CREATE TABLE move_motifs (
    game_id            bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    ply                int NOT NULL,
    config_id          bigint NOT NULL REFERENCES analysis_configs (id),
    classifier_version int NOT NULL,
    detector_version   int NOT NULL,
    motif              text NOT NULL,
    confidence         text NOT NULL,       -- 'confirmed' or 'possible'
    detail             text NOT NULL,       -- one sentence for the UI
    PRIMARY KEY (game_id, ply, config_id, classifier_version, detector_version, motif)
);

-- Which games were scanned, so a game with no findings is told apart from one never scanned.
CREATE TABLE motif_scans (
    game_id            bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    config_id          bigint NOT NULL REFERENCES analysis_configs (id),
    classifier_version int NOT NULL,
    detector_version   int NOT NULL,
    scanned_at         timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (game_id, config_id, classifier_version, detector_version)
);
```

## Frontend

- `/weaknesses` page in the nav. One card per motif with its name, a one-line explanation, counts,
  "last 10 games vs all" rates with a trend arrow, a confidence badge, and up to 5 example positions
  linking to Review (`/games/:id?ply=N`). `too_early` motifs are shown apart and say "Too early to
  tell"; `not_seen` motifs are listed briefly.
- Review: the analysis panel shows the motif tags of the selected move (name, `possible` marked as
  such, and the detail sentence).
- Practice: a motif filter (all, or one motif), using `?motif=`.
- Puzzles: the Lichess themes of the player's recurring weaknesses come first, most occurrences
  first: `hanging_piece` → `hangingPiece`, `allowed_fork` and `missed_fork` → `fork`, `allowed_pin` →
  `pin`, `allowed_mate` and `missed_mate` → `mateIn1` and `mateIn2`, `missed_capture` → `hangingPiece`.
