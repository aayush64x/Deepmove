package app.deepmove.training;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import app.deepmove.drills.Drill;
import app.deepmove.drills.DrillListItem;
import app.deepmove.drills.DrillRules;
import app.deepmove.insights.InsightsResponse.PhaseInsight;
import app.deepmove.practice.PracticePosition;
import app.deepmove.practice.PracticeSchedule;
import app.deepmove.practice.PracticeService.ScheduledPosition;

// Picks the items of a new Today plan and counts the streak (rules in docs/contracts/training.md).
// Pure functions over data the services already have, so the rules are tested without a database.
final class TrainingPlanner {

    static final String PRACTICE = "practice";
    static final String DRILL = "drill";
    static final String THEME = "theme";

    static final int PRACTICE_ITEMS = 5;

    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

    record Theme(String key, String title, String reason) {
    }

    // The core skills to train at each rating, lowest band first (the same as on the Puzzles page).
    // A player without a rating yet gets the first band.
    private static final List<Theme> CORE_THEMES_UNDER_1200 = List.of(
            new Theme("hangingPiece", "Hanging piece",
                    "Below 1200 most games are won and lost by pieces left undefended."),
            new Theme("fork", "Fork", "Forks are the most common way to win material."),
            new Theme("mateIn1", "Mate in 1",
                    "Seeing mate in one stops you from missing quick wins, and from walking into them."));
    private static final List<Theme> CORE_THEMES_UNDER_1800 = List.of(
            new Theme("fork", "Fork", "Forks are the most common way to win material."),
            new Theme("pin", "Pin", "Pins win material and tie down defenders."),
            new Theme("mateIn2", "Mate in 2", "Seeing a mate two moves ahead turns attacks into wins."));
    private static final List<Theme> CORE_THEMES_FROM_1800 = List.of(
            new Theme("discoveredAttack", "Discovered attack",
                    "Discovered attacks hide one threat behind another, so they are easy to miss."),
            new Theme("skewer", "Skewer", "Skewers win the piece standing behind a bigger one."),
            new Theme("defensiveMove", "Defensive move",
                    "Strong opponents attack well: finding the only defence saves many games."));

    static List<Theme> coreThemes(Integer rating) {
        if (rating == null || rating < 1200) {
            return CORE_THEMES_UNDER_1200;
        }
        return rating < 1800 ? CORE_THEMES_UNDER_1800 : CORE_THEMES_FROM_1800;
    }

    private TrainingPlanner() {
    }

    // `positions` in review order (PracticeService.scheduledPositions), `drills` in the file's order.
    // `zone` gives the local date a game was played on. `rating` is the player's latest rating, or null.
    static List<PlannedItem> plan(List<ScheduledPosition> positions, List<DrillListItem> drills,
            List<PhaseInsight> phases, Integer rating, LocalDate today, ZoneId zone) {
        List<PlannedItem> items = new ArrayList<>();
        positions.stream()
                .filter(item -> !item.review().status().equals(PracticeSchedule.LATER))
                .limit(PRACTICE_ITEMS)
                .forEach(item -> items.add(practiceItem(item, zone)));
        PlannedItem drill = drillItem(drills);
        if (drill != null) {
            items.add(drill);
        }
        items.add(themeItem(phases, rating, today));
        return items;
    }

    // Consecutive training days counting back from today, or from yesterday when today has none yet.
    static int streak(Set<LocalDate> trainingDays, LocalDate today) {
        LocalDate day = trainingDays.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (trainingDays.contains(day)) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    private static PlannedItem practiceItem(ScheduledPosition item, ZoneId zone) {
        PracticePosition position = item.position();
        PracticeSchedule.Review review = item.review();
        String reason;
        if (review.status().equals(PracticeSchedule.NEW)) {
            reason = "New %s from your game vs %s on %s (\u2212%d win%%).".formatted(position.label(),
                    position.opponentUsername(), shortDate(position.playedAt().atZone(zone).toLocalDate()),
                    Math.round(position.winLoss()));
        } else if (review.lastCorrect()) {
            reason = "You found this on %s. Check it stuck.".formatted(shortDate(review.lastCountedOn()));
        } else {
            reason = "You missed this on %s. Try it again.".formatted(shortDate(review.lastCountedOn()));
        }
        return PlannedItem.practice(moveTitle(position), reason, position.gameId(), position.ply());
    }

    // "13... Rac8?? vs Ti_yng" for a Black blunder on move 13.
    static String moveTitle(PracticePosition position) {
        int moveNumber = (position.ply() + 1) / 2;
        String dots = position.ply() % 2 == 1 ? "." : "...";
        String marker = position.label().equals("blunder") ? "??" : "?";
        return "%d%s %s%s vs %s".formatted(moveNumber, dots, position.playedSan(), marker,
                position.opponentUsername());
    }

    // A drill tried but never won first; otherwise the first drill never finished.
    private static PlannedItem drillItem(List<DrillListItem> drills) {
        for (DrillListItem drill : drills) {
            if (DrillRules.FAILED.equals(drill.bestResult())) {
                String reason = "Played %d %s, not won yet.".formatted(drill.finishedSessions(),
                        drill.finishedSessions() == 1 ? "time" : "times");
                return PlannedItem.drill(drill.title(), reason, drill.id());
            }
        }
        for (DrillListItem drill : drills) {
            if (drill.bestResult() == null) {
                String goal = drill.goal().equals(Drill.WIN) ? "win it" : "hold the draw";
                return PlannedItem.drill(drill.title(), "New drill: " + goal + ".", drill.id());
            }
        }
        return null;
    }

    private static PlannedItem themeItem(List<PhaseInsight> phases, Integer rating, LocalDate today) {
        List<Theme> candidates = new ArrayList<>();
        PhaseInsight worst = worstPhase(phases);
        if (worst != null) {
            int totalBlunders = phases.stream().mapToInt(PhaseInsight::blunders).sum();
            String title = Character.toUpperCase(worst.phase().charAt(0)) + worst.phase().substring(1);
            candidates.add(new Theme(worst.phase(), title, "Most of your blunders are in the %s (%d of %d)."
                    .formatted(worst.phase(), worst.blunders(), totalBlunders)));
        }
        candidates.addAll(coreThemes(rating));
        Theme theme = candidates.get((int) (today.toEpochDay() % candidates.size()));
        return PlannedItem.theme(theme.title(), theme.reason(), theme.key());
    }

    // The phase with the most blunders (then the most mistakes); null when there are no blunders.
    private static PhaseInsight worstPhase(List<PhaseInsight> phases) {
        PhaseInsight worst = null;
        for (PhaseInsight phase : phases) {
            if (phase.blunders() == 0) {
                continue;
            }
            if (worst == null || phase.blunders() > worst.blunders()
                    || (phase.blunders() == worst.blunders() && phase.mistakes() > worst.mistakes())) {
                worst = phase;
            }
        }
        return worst;
    }

    private static String shortDate(LocalDate date) {
        return date.format(SHORT_DATE);
    }
}
