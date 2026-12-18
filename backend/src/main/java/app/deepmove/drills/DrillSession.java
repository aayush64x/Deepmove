package app.deepmove.drills;

import java.util.List;

// One row of drill_sessions. `moves` are the UCI moves of both sides since the drill's FEN.
// `result` is null while the game goes on.
record DrillSession(long id, String drillId, List<String> moves, boolean goalInReach, boolean slipped, String result) {

    boolean isOver() {
        return result != null;
    }
}
