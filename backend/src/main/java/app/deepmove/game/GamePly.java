package app.deepmove.game;

// One half-move as the replay screen needs it. The position before ply 1 is the game's initialFen.
// `analysis` is null until the game is analyzed.
public record GamePly(
        int ply,
        String color,
        String san,
        String uci,
        String fenAfter,
        Integer clockMs,
        PlyAnalysis analysis) {
}
