package app.deepmove.training;

// An item of a new Today plan, before it is stored. Only the fields of its kind are set.
record PlannedItem(String kind, String title, String reason, Long gameId, Integer ply, String drillId, String theme) {

    static PlannedItem practice(String title, String reason, long gameId, int ply) {
        return new PlannedItem(TrainingPlanner.PRACTICE, title, reason, gameId, ply, null, null);
    }

    static PlannedItem drill(String title, String reason, String drillId) {
        return new PlannedItem(TrainingPlanner.DRILL, title, reason, null, null, drillId, null);
    }

    static PlannedItem theme(String title, String reason, String theme) {
        return new PlannedItem(TrainingPlanner.THEME, title, reason, null, null, null, theme);
    }
}
