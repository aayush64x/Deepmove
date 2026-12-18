package app.deepmove.pgn;

// One half-move of a game. `ply` starts at 1, `color` is "white" or "black".
// `clockMs` is the mover's clock after the move, or null when the PGN has no %clk comment.
public record ParsedPly(
        int ply,
        String color,
        String san,
        String uci,
        String fenBefore,
        String fenAfter,
        Integer clockMs) {
}
