package app.deepmove.classification;

import app.deepmove.engine.Eval;

// Everything the classifier needs to judge one move.
//   evalBefore: eval of the position the move was played from (position ply - 1), White's point of view.
//   evalAfter:  eval of the position the move led to (position ply), White's point of view.
//   bestUci:    the engine's best move in the position before; null if unknown.
public record ClassifierPly(
        int ply,
        boolean moverIsWhite,
        String playedUci,
        String bestUci,
        Eval evalBefore,
        Eval evalAfter) {
}
