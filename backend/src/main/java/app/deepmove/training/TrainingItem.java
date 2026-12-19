package app.deepmove.training;

// One item of the Today plan (docs/contracts/training.md). `kind` is "practice", "drill" or "theme";
// only the fields of that kind are set: gameId and ply, drillId, or theme.
public record TrainingItem(
        long id,
        String kind,
        String title,
        String reason,
        boolean done,
        Long gameId,
        Integer ply,
        String drillId,
        String theme) {
}
