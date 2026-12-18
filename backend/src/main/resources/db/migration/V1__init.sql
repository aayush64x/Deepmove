-- Users of Deepmove, linked to their Chess.com account.
CREATE TABLE users (
    id                bigserial PRIMARY KEY,
    chesscom_username text UNIQUE,
    created_at        timestamptz NOT NULL DEFAULT now()
);
