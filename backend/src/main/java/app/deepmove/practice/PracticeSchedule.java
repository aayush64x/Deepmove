package app.deepmove.practice;

import java.time.LocalDate;
import java.util.List;

// The review schedule of one practice position (docs/contracts/training.md): simple Leitner boxes.
// Only the first try of a day counts. A miss puts the position back in box 0, due the next day;
// a correct try (best or good) moves it up one box, due after 2, 4, 8 or 16 days.
public final class PracticeSchedule {

    public static final String DUE = "due";
    public static final String NEW = "new";
    public static final String LATER = "later";

    // Days until the next review for box 1, 2, 3 and 4.
    private static final int[] INTERVAL_DAYS = {2, 4, 8, 16};
    private static final int TOP_BOX = INTERVAL_DAYS.length;

    // One stored try: the local day it was made and its result ('best', 'good' or 'miss').
    public record Attempt(LocalDate day, String result) {
    }

    // `dueOn` and `lastCountedOn` are null for a position never tried.
    public record Review(String status, int box, LocalDate dueOn, LocalDate lastCountedOn, boolean lastCorrect) {
    }

    private PracticeSchedule() {
    }

    // `attempts` oldest first.
    public static Review review(List<Attempt> attempts, LocalDate today) {
        int box = 0;
        LocalDate dueOn = null;
        LocalDate lastCountedOn = null;
        boolean lastCorrect = false;

        for (Attempt attempt : attempts) {
            if (attempt.day().equals(lastCountedOn)) {
                continue;
            }
            lastCountedOn = attempt.day();
            lastCorrect = !attempt.result().equals(PracticeJudge.MISS);
            if (lastCorrect) {
                box = Math.min(box + 1, TOP_BOX);
                dueOn = attempt.day().plusDays(INTERVAL_DAYS[box - 1]);
            } else {
                box = 0;
                dueOn = attempt.day().plusDays(1);
            }
        }

        String status;
        if (dueOn == null) {
            status = NEW;
        } else if (dueOn.isAfter(today)) {
            status = LATER;
        } else {
            status = DUE;
        }
        return new Review(status, box, dueOn, lastCountedOn, lastCorrect);
    }
}
