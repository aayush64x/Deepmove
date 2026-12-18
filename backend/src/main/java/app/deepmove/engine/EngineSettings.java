package app.deepmove.engine;

import org.springframework.boot.context.properties.ConfigurationProperties;

// `deepmove.engine` in application.yml (see docs/contracts/slice-2.md).
// Stockfish stops at `depth` or after `moveTimeCapMs`, whichever comes first.
@ConfigurationProperties("deepmove.engine")
public record EngineSettings(
        String path,
        int depth,
        int moveTimeCapMs,
        int threads,
        int hashMb,
        int poolSize) {

    // We always ask for one line. Kept as a constant because it is part of a stored analysis config.
    public static final int MULTIPV = 1;
}
