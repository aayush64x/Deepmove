package app.deepmove.drills;

// Answer of POST /api/drills/{drillId}/sessions: a new game from the drill's position.
public record DrillSessionResponse(long sessionId, String drillId, String fen, String playerColor, String goal) {
}
