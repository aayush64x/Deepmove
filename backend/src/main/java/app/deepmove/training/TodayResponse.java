package app.deepmove.training;

import java.time.LocalDate;
import java.util.List;

// GET /api/training/today (docs/contracts/training.md).
public record TodayResponse(
        LocalDate date,
        int streakDays,
        boolean trainedToday,
        int practiceDue,
        List<TrainingItem> items) {
}
