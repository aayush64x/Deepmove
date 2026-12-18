package app.deepmove.analysis;

import app.deepmove.engine.Eval;

// A row of `position_evals` as the classifier needs it. `eval` is from White's point of view.
public record StoredPositionEval(int ply, Eval eval, String bestUci) {
}
