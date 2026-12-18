package app.deepmove.analysis;

// One row of `moves`, with only what analysis needs. `fenAfter` is position `ply`.
public record MoveToAnalyze(int ply, String color, String uci, String fenAfter) {
}
