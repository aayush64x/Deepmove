package app.deepmove.importer;

import java.util.Optional;

// How much POST /api/sync imports (docs/contracts/slice-1-import.md and slice-3.md).
public enum SyncMode {
    // The latest 20 matching games, new or not.
    LATEST_20("latest20"),
    // Every new game in the newest month already fetched and any newer months.
    INCREMENTAL("incremental");

    // How the mode is written in the request body.
    private final String apiValue;

    SyncMode(String apiValue) {
        this.apiValue = apiValue;
    }

    // "latest20" -> LATEST_20; empty when the value is not a known mode.
    public static Optional<SyncMode> fromApiValue(String value) {
        for (SyncMode mode : values()) {
            if (mode.apiValue.equals(value)) {
                return Optional.of(mode);
            }
        }
        return Optional.empty();
    }
}
