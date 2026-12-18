package app.deepmove.importer;

import java.time.Instant;

// The state of the background import, as GET /api/sync/status shows it.
// It is immutable: SyncService replaces the whole record whenever something changes,
// so a reader always sees a consistent set of fields.
public record SyncStatus(
        boolean running,
        Integer gamesAdded,
        Integer gamesSkipped,
        Instant startedAt,
        Instant finishedAt,
        String error) {

    // Before the first import every field except `running` is null.
    public static SyncStatus notStarted() {
        return new SyncStatus(false, null, null, null, null, null);
    }

    public static SyncStatus started(Instant startedAt) {
        return new SyncStatus(true, 0, 0, startedAt, null, null);
    }

    public SyncStatus withCounts(int added, int skipped) {
        return new SyncStatus(running, added, skipped, startedAt, finishedAt, error);
    }

    // `errorMessage` is null when the import succeeded.
    public SyncStatus finished(Instant finishedAt, String errorMessage) {
        return new SyncStatus(false, gamesAdded, gamesSkipped, startedAt, finishedAt, errorMessage);
    }
}
