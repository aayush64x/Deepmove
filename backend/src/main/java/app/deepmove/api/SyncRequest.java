package app.deepmove.api;

// Body of POST /api/sync. "latest20" is the only mode in this slice.
public record SyncRequest(String mode) {
}
