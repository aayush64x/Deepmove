package app.deepmove.drills;

// Body of POST /api/drills/sessions/{id}/moves. `uci` like "d1d7"; promotions end with the piece letter.
public record DrillMoveRequest(String uci) {
}
