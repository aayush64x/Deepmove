-- Deepmove for any player (docs/contracts/players.md): every Chess.com username is its own player
-- with its own settings, and the app shows the player that was picked last.

-- When this player was last picked on the setup page. The newest one is the current player.
ALTER TABLE users ADD COLUMN selected_at timestamptz NOT NULL DEFAULT now();
-- Chess.com time classes to import: any of 'bullet', 'blitz', 'rapid', 'daily'.
ALTER TABLE users ADD COLUMN time_classes text[] NOT NULL DEFAULT '{rapid}';
-- The rating the player is aiming for, shown on the Summary page. Null: no goal set.
ALTER TABLE users ADD COLUMN rating_goal int;
-- The player's time zone: "today", streaks and time of day are counted in it.
ALTER TABLE users ADD COLUMN time_zone text NOT NULL DEFAULT 'UTC';
-- Players saved before this migration keep the zone and goal the app used for them so far.
UPDATE users SET time_zone = 'America/Chicago', rating_goal = 1500;

-- Two players of this app can be in the same Chess.com game, and each needs their own row.
ALTER TABLE games DROP CONSTRAINT games_source_source_game_id_key;
ALTER TABLE games ADD CONSTRAINT games_user_source_game_key UNIQUE (user_id, source, source_game_id);

-- Drill sessions and the Today plan belong to a player too. Existing rows go to the first player
-- (the only one so far); rows from before any player was saved are dropped.
ALTER TABLE drill_sessions ADD COLUMN user_id bigint REFERENCES users (id) ON DELETE CASCADE;
UPDATE drill_sessions SET user_id = (SELECT min(id) FROM users);
DELETE FROM drill_sessions WHERE user_id IS NULL;
ALTER TABLE drill_sessions ALTER COLUMN user_id SET NOT NULL;

ALTER TABLE training_plan_items ADD COLUMN user_id bigint REFERENCES users (id) ON DELETE CASCADE;
UPDATE training_plan_items SET user_id = (SELECT min(id) FROM users);
DELETE FROM training_plan_items WHERE user_id IS NULL;
ALTER TABLE training_plan_items ALTER COLUMN user_id SET NOT NULL;
ALTER TABLE training_plan_items DROP CONSTRAINT training_plan_items_day_position_key;
ALTER TABLE training_plan_items ADD CONSTRAINT training_plan_items_user_day_position_key
    UNIQUE (user_id, day, position);
