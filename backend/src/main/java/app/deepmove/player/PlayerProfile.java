package app.deepmove.player;

import java.time.OffsetDateTime;

// Both fields are null until the player saves a username.
public record PlayerProfile(String chesscomUsername, OffsetDateTime lastSyncedAt) {
}
