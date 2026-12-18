-- Endgame and drill practice (docs/contracts/drills.md).
-- One row per drill played against the engine. The drills themselves live in
-- src/main/resources/drills/drills.json, so drill_id is not a foreign key.
CREATE TABLE drill_sessions (
    id            bigserial PRIMARY KEY,
    drill_id      text NOT NULL,
    moves         text NOT NULL DEFAULT '',       -- UCI moves of both sides, space separated
    goal_in_reach boolean NOT NULL DEFAULT true,
    slipped       boolean NOT NULL DEFAULT false, -- the goal went out of reach at least once
    result        text,                           -- null while playing, then 'success' or 'failed'
    end_reason    text,                           -- checkmate, stalemate, threefold_repetition, ...
    started_at    timestamptz NOT NULL DEFAULT now(),
    finished_at   timestamptz
);

CREATE INDEX drill_sessions_drill_id ON drill_sessions (drill_id);
