package app.deepmove.drills;

// Answer of POST /api/drills/sessions/{id}/moves (docs/contracts/drills.md).
// `reply` is null when the player's move ended the game; `outcome` is null while the game goes on.
public record DrillMoveResponse(
        PlayedMove yourMove,
        PlayedMove reply,
        String fen,
        DrillRules.Outcome outcome,
        boolean goalSlipped) {

    public record PlayedMove(String uci, String san) {
    }
}
