package app.deepmove.pgn;

import java.util.List;

// What we keep from a PGN: a few headers and every ply with the positions around it.
// `eco` and `ecoUrl` are null when the PGN has no such header.
public record ParsedGame(
        String eco,
        String ecoUrl,
        String initialFen,
        List<ParsedPly> plies) {
}
