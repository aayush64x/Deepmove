package app.deepmove.drills;

// One item of GET /api/drills: the drill plus how the player has done on it.
// `bestResult` is "success", "failed", or null when no session of this drill has finished.
public record DrillListItem(
        String id,
        String title,
        String category,
        String fen,
        String playerColor,
        String goal,
        String hint,
        String bestResult,
        int finishedSessions) {

    static DrillListItem of(Drill drill, DrillRepository.DrillRecord record) {
        String bestResult = null;
        int finished = 0;
        if (record != null) {
            bestResult = record.anySuccess() ? DrillRules.SUCCESS : DrillRules.FAILED;
            finished = record.finishedSessions();
        }
        return new DrillListItem(drill.id(), drill.title(), drill.category(), drill.fen(), drill.playerColor(),
                drill.goal(), drill.hint(), bestResult, finished);
    }
}
