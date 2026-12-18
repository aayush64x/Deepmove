package app.deepmove.engine;

import java.util.List;

// What the engine found in one position. `eval` is from WHITE's point of view (already converted).
// `bestUci` is null only when the position has no legal move. `pvUci` starts with `bestUci`.
public record PositionAnalysis(Eval eval, int depthReached, String bestUci, List<String> pvUci) {
}
