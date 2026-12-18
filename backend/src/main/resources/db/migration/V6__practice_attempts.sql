-- Practice: retry mistakes (docs/contracts/practice.md).
-- Every checked try at one of the player's mistakes or blunders. Nothing reads it yet;
-- it is kept for spaced repetition later.
CREATE TABLE practice_attempts (
    id         bigserial PRIMARY KEY,
    game_id    bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    ply        int NOT NULL,
    uci        text NOT NULL,
    result     text NOT NULL,      -- 'best', 'good' or 'miss'
    created_at timestamptz NOT NULL DEFAULT now()
);
