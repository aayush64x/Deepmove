-- When the player's games were last imported from Chess.com (filled in by Slice 2).
ALTER TABLE users ADD COLUMN last_synced_at timestamptz;
