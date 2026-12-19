package app.deepmove.player;

import java.time.OffsetDateTime;
import java.util.List;

// The current player and their settings (docs/contracts/players.md).
// Before any username is saved: username, lastSyncedAt and ratingGoal are null, the rest are defaults.
public record PlayerProfile(
        String chesscomUsername,
        OffsetDateTime lastSyncedAt,
        List<String> timeClasses,
        Integer ratingGoal,
        String timeZone) {

    public static final List<String> DEFAULT_TIME_CLASSES = List.of("rapid");
    public static final String DEFAULT_TIME_ZONE = "UTC";

    static PlayerProfile none() {
        return new PlayerProfile(null, null, DEFAULT_TIME_CLASSES, null, DEFAULT_TIME_ZONE);
    }
}
