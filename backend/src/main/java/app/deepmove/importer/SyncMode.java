package app.deepmove.importer;

// How much POST /api/sync imports (docs/contracts/slice-1-import.md and slice-3.md).
public enum SyncMode {
    // The latest 20 matching games, new or not.
    LATEST_20,
    // Every new game in the newest month already fetched and any newer months.
    INCREMENTAL
}
