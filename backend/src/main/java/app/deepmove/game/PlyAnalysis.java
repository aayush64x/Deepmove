package app.deepmove.game;

import java.util.List;

import app.deepmove.engine.Eval;

// The analysis of one ply, as GET /api/games/{id} shows it (docs/contracts/slice-2.md).
//   evalAfter: White's point of view.
//   bestUci, bestSan, bestLine: the engine's choice in the position BEFORE this ply.
//   winBefore, winAfter, winLoss: the mover's point of view.
public record PlyAnalysis(
        Eval evalAfter,
        String bestUci,
        String bestSan,
        List<String> bestLine,
        double winBefore,
        double winAfter,
        double winLoss,
        String label,
        List<String> flags) {
}
