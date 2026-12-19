# Training contract: review schedule and the Today plan

PRD 3.7 "Training Recommendations", built only from what exists: Practice positions
(practice.md), Drills (drills.md) and Lichess theme links (the Puzzles page). No new data source,
no LLM.

"Today" and every day boundary below are counted in `deepmove.insights.time-zone`
(America/Chicago by default), the same zone as the Insights page.

## Review schedule for Practice (Leitner boxes)

Every practice position gets a schedule from its rows in `practice_attempts`:

- Only the **first try of a day** on a position counts. Trying again after a miss (or after the
  answer was shown) the same day changes nothing.
- A position starts in box 0 with no due date (`new`).
- A counted `miss` puts it back in box 0, due the next day.
- A counted `best` or `good` moves it up one box (at most box 4), due after 2, 4, 8 or 16 days for
  box 1, 2, 3 or 4.

`GET /api/practice/positions` (practice.md) gets two more fields per item:

```json
{ "...": "...", "reviewStatus": "due", "dueOn": "2026-12-18" }
```

- `reviewStatus`: `due` (tried before and `dueOn` is today or earlier), `new` (never tried) or
  `later` (due after today).
- `dueOn`: the local date it is due, `null` for `new`.
- Order: `due` first (earliest `dueOn` first), then `new`, then `later` (earliest `dueOn` first).
  Within the same status and date: newest games first, then ply order, as before. `limit` is applied
  after this order.

## GET /api/training/today

```json
{
  "date": "2026-12-18",
  "streakDays": 3,
  "trainedToday": true,
  "practiceDue": 7,
  "items": [
    {
      "id": 41,
      "kind": "practice",
      "title": "13... Rac8?? vs Ti_yng",
      "reason": "You missed this on Dec 16. Try it again.",
      "done": true,
      "gameId": 6,
      "ply": 26,
      "drillId": null,
      "theme": null
    },
    { "id": 46, "kind": "drill", "title": "Lucena: build a bridge",
      "reason": "Played 2 times, not won yet.", "done": false, "drillId": "lucena", "...": null },
    { "id": 47, "kind": "theme", "title": "Fork",
      "reason": "Forks are the most common way to win material.", "done": false, "theme": "fork", "...": null }
  ]
}
```

The plan is made the first time this is called on a day and stored, so it does not change while the
player works through it. It holds, in this order:

1. Up to 5 `practice` items: the first positions of the Practice order (above) that are `due` or
   `new`. Reasons:
   - `due`, last counted try a miss: "You missed this on {date}. Try it again."
   - `due`, last counted try correct: "You found this on {date}. Check it stuck."
   - `new`: "New {label} from your game vs {opponent} on {date} (−{winLoss} win%)."
   - `title`: "{move number}. {san}{marker} vs {opponent}" (`13... Rac8?? vs Ti_yng` for Black).
2. At most 1 `drill`: the first drill in the file's order that has finished sessions but none won
   ("Played {n} times, not won yet."); otherwise the first drill never finished ("New drill: {goal
   text}."). None when every drill is won.
3. 1 `theme`: a Lichess training theme. The candidates are the game phase with the most blunders
   (when there is one: "Most of your blunders are in the {phase} ({n} of {total}).") and the fixed
   core `hangingPiece`, `fork`, `mateIn1` (reasons as on the Puzzles page). The day picks one:
   candidate number `epochDay % candidates`.

`done`:

- `practice`: there is a try on that position today.
- `drill`: a session of that drill finished today (won or not).
- `theme`: marked done with the endpoint below (the page does it when the link is opened).

`streakDays`: consecutive days with any training, counting back from today, or from yesterday when
nothing is done yet today (the streak is not lost until the day is over). A training day is a day
with a practice try, a finished drill session or a theme marked done. `trainedToday` says whether
today is one of them. `practiceDue`: all practice positions `due` today, not only the 5 in the plan.

## POST /api/training/items/{id}/done

No body. Marks the item done (stores the time; marking twice keeps the first time) and answers
`200` with the same body as `GET /api/training/today`. `404`
`{ "error": "training_item_not_found", ... }` when there is no such item for today.

## Storage (Flyway V10)

```sql
CREATE TABLE training_plan_items (
    id       bigserial PRIMARY KEY,
    day      date NOT NULL,
    position int NOT NULL,          -- order on the page
    kind     text NOT NULL,         -- 'practice', 'drill' or 'theme'
    title    text NOT NULL,
    reason   text NOT NULL,
    game_id  bigint REFERENCES games (id) ON DELETE CASCADE,
    ply      int,
    drill_id text,
    theme    text,
    done_at  timestamptz,           -- set by POST .../done
    UNIQUE (day, position)
);
```

## Frontend

- `/training` page ("Training" in the nav): streak, the Today plan with a check per item, and a
  link to each item (Practice opens at that position with `/practice?game={id}&ply={ply}`, a drill
  opens its board, a theme opens Lichess in a new tab and marks the item done).
- Practice shows "Due today", "New" or "Next review {date}" for each position.
