-- Games imported from Chess.com, one row per game, seen from the player's side.
CREATE TABLE games (
    id              bigserial PRIMARY KEY,
    user_id         bigint NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    source          text NOT NULL,                 -- 'chesscom'
    source_game_id  text NOT NULL,                 -- Chess.com's game uuid
    url             text,
    pgn             text NOT NULL,
    player_color    text NOT NULL,                 -- 'white' or 'black'
    white_username  text NOT NULL,
    black_username  text NOT NULL,
    white_rating    int,
    black_rating    int,
    player_result   text NOT NULL,                 -- 'win', 'loss' or 'draw'
    result_reason   text,                          -- Chess.com code, e.g. 'resigned'
    time_class      text,
    time_control    text,
    rated           boolean,
    eco             text,
    opening_name    text,
    played_at       timestamptz NOT NULL,          -- when the game ended
    ply_count       int NOT NULL,
    initial_fen     text NOT NULL,
    analysis_status text NOT NULL DEFAULT 'not_analyzed',
    imported_at     timestamptz NOT NULL DEFAULT now(),
    -- Importing the same game twice must not create a second row.
    UNIQUE (source, source_game_id)
);

-- The games list is shown newest first for one player.
CREATE INDEX games_user_played_at_idx ON games (user_id, played_at DESC);

-- Every half-move of a game, so the UI can replay it without parsing the PGN.
CREATE TABLE moves (
    game_id    bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    ply        int NOT NULL,                       -- starts at 1
    color      text NOT NULL,                      -- 'white' or 'black'
    san        text NOT NULL,
    uci        text NOT NULL,
    fen_before text NOT NULL,
    fen_after  text NOT NULL,
    clock_ms   int,                                -- mover's clock after the move, if known
    PRIMARY KEY (game_id, ply)
);
