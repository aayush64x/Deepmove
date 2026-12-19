-- Training: the Today plan (docs/contracts/training.md).
-- Made the first time the plan is asked for on a day and kept, so it does not change while the
-- player works through it. Practice and drill items are done when there is a try or a finished
-- session that day; done_at is set when an item is marked done by hand (theme links).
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
    done_at  timestamptz,
    UNIQUE (day, position)
);
