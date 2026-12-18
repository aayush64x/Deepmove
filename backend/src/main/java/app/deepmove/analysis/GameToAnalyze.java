package app.deepmove.analysis;

import java.util.List;

// A game's start position and moves (in ply order), loaded for analysis.
public record GameToAnalyze(long gameId, String initialFen, List<MoveToAnalyze> moves) {

    // Number of positions: the start position plus one after each move.
    public int positionCount() {
        return moves.size() + 1;
    }

    // Position k = the position after k plies. Position 0 is the start position.
    public String fenOfPosition(int k) {
        if (k == 0) {
            return initialFen;
        }
        return moves.get(k - 1).fenAfter();
    }
}
