package app.deepmove.api;

// Body of POST /api/sync. `mode` is "latest20" (the default) or "incremental" (docs/contracts/slice-3.md).
public record SyncRequest(String mode) {
}
