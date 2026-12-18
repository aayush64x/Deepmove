-- Engine analysis (Slice 2).
--
-- Ply numbering, used by every table below:
--   position k = the position after k plies. Position 0 is the start position (games.initial_fen),
--   position k (k >= 1) is moves.fen_after of ply k.
--   Move k (moves.ply = k) is played from position k-1 and leads to position k.

-- One row per distinct set of engine settings. Evals made with different settings are kept apart,
-- so changing the settings means a game is analyzed again instead of mixing old and new numbers.
CREATE TABLE analysis_configs (
    id               bigserial PRIMARY KEY,
    engine_name      text NOT NULL,                -- from the engine's "id name", e.g. 'Stockfish 17.1'
    depth            int NOT NULL,
    move_time_cap_ms int NOT NULL,
    multipv          int NOT NULL,
    hash_mb          int NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    UNIQUE (engine_name, depth, move_time_cap_ms, multipv, hash_mb)
);

-- The work queue. Workers claim jobs with SELECT ... FOR UPDATE SKIP LOCKED.
CREATE TABLE analysis_jobs (
    id          bigserial PRIMARY KEY,
    game_id     bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    config_id   bigint NOT NULL REFERENCES analysis_configs (id),
    status      text NOT NULL DEFAULT 'queued',    -- 'queued', 'running', 'done' or 'failed'
    attempts    int NOT NULL DEFAULT 0,            -- how many times a worker has claimed this job
    last_error  text,
    locked_at   timestamptz,                       -- when a worker claimed it
    created_at  timestamptz NOT NULL DEFAULT now(),
    finished_at timestamptz
);

-- A game can have many finished jobs, but at most one waiting or running.
CREATE UNIQUE INDEX analysis_jobs_one_open_job_per_game
    ON analysis_jobs (game_id) WHERE status IN ('queued', 'running');

CREATE INDEX analysis_jobs_queued_idx ON analysis_jobs (created_at, id) WHERE status = 'queued';

-- The engine's verdict on each position (ply 0..N, see the top of this file).
-- cp and mate are from WHITE's point of view; exactly one of them is set.
-- mate = 0 means the side to move is checkmated.
CREATE TABLE position_evals (
    game_id       bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    ply           int NOT NULL,
    config_id     bigint NOT NULL REFERENCES analysis_configs (id),
    cp            int,
    mate          int,
    depth_reached int NOT NULL,                    -- 0 when the engine was not asked (checkmate, stalemate)
    best_uci      text,                            -- best move in this position; null when there is none
    pv            text,                            -- principal variation, UCI moves separated by spaces
    pv_san        text,                            -- first moves of pv (up to 6) in SAN, separated by spaces
    PRIMARY KEY (game_id, ply, config_id)
);

-- The verdict on each move (ply 1..N), made by the classifier from position_evals.
-- Kept per classifier version so new rules can be tried without running the engine again.
CREATE TABLE move_analyses (
    game_id            bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    ply                int NOT NULL,
    config_id          bigint NOT NULL REFERENCES analysis_configs (id),
    classifier_version int NOT NULL,
    eval_before_cp     int,                        -- White's point of view, = position_evals of ply - 1
    eval_before_mate   int,
    eval_after_cp      int,                        -- White's point of view, = position_evals of ply
    eval_after_mate    int,
    win_before         numeric(4, 1) NOT NULL,     -- win % from the MOVER's point of view
    win_after          numeric(4, 1) NOT NULL,
    win_loss           numeric(4, 1) NOT NULL,
    label              text NOT NULL,              -- 'best', 'good', 'inaccuracy', 'mistake' or 'blunder'
    flags              text[] NOT NULL DEFAULT '{}',  -- any of 'missed_mate', 'missed_win'
    PRIMARY KEY (game_id, ply, config_id, classifier_version)
);

-- The settings of the evals the UI shows for a game. Set when an analysis finishes,
-- so a game that is being analyzed again keeps showing its previous analysis.
ALTER TABLE games ADD COLUMN analysis_config_id bigint REFERENCES analysis_configs (id);
