-- What we last got from Chess.com for each monthly archive (Slice 3), so an incremental sync can ask
-- "has this month changed?" (If-None-Match / If-Modified-Since) instead of downloading it again.
CREATE TABLE sync_state (
    id              bigserial PRIMARY KEY,
    user_id         bigint NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    archive_url     text NOT NULL,                 -- e.g. https://api.chess.com/pub/player/x/games/2026/12
    etag            text,                          -- ETag header of the last fetch, as sent
    last_modified   text,                          -- Last-Modified header of the last fetch, as sent
    last_fetched_at timestamptz NOT NULL,
    UNIQUE (user_id, archive_url)
);
