package app.deepmove.analysis;

import java.util.List;

import app.deepmove.engine.Eval;

// A row to write into `position_evals`. `eval` is from White's point of view.
// `bestUci` is null and the lists are empty when the position has no legal move.
public record NewPositionEval(
        int ply,
        Eval eval,
        int depthReached,
        String bestUci,
        List<String> pvUci,
        List<String> pvSan) {
}
