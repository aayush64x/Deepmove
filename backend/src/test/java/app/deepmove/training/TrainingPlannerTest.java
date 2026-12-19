package app.deepmove.training;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import app.deepmove.drills.DrillListItem;

import static org.assertj.core.api.Assertions.assertThat;

class TrainingPlannerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);
    private static final ZoneId ZONE = ZoneId.of("America/Chicago");

    @Test
    void streakCountsBackFromToday() {
        Set<LocalDate> days = Set.of(TODAY, TODAY.minusDays(1), TODAY.minusDays(2), TODAY.minusDays(4));

        assertThat(TrainingPlanner.streak(days, TODAY)).isEqualTo(3);
    }

    @Test
    void streakCountsFromYesterdayUntilTodayIsTrained() {
        Set<LocalDate> days = Set.of(TODAY.minusDays(1), TODAY.minusDays(2));

        assertThat(TrainingPlanner.streak(days, TODAY)).isEqualTo(2);
        assertThat(TrainingPlanner.streak(Set.of(TODAY.minusDays(2)), TODAY)).isZero();
        assertThat(TrainingPlanner.streak(Set.of(), TODAY)).isZero();
    }

    @Test
    void aNewDrillWhenNoneWasLost() {
        List<PlannedItem> plan = TrainingPlanner.plan(List.of(),
                List.of(drill("queen-mate", "success", 2), drill("rook-mate", null, 0)), List.of(), null, TODAY, ZONE);

        assertThat(plan).hasSize(2);
        assertThat(plan.get(0).drillId()).isEqualTo("rook-mate");
        assertThat(plan.get(0).reason()).isEqualTo("New drill: win it.");
    }

    @Test
    void noDrillWhenEveryDrillIsWon() {
        List<PlannedItem> plan = TrainingPlanner.plan(List.of(), List.of(drill("queen-mate", "success", 1)),
                List.of(), null, TODAY, ZONE);

        assertThat(plan).extracting(PlannedItem::kind).containsExactly(TrainingPlanner.THEME);
        // Without blunders the theme is one of the core three, picked by the day.
        assertThat(plan.get(0).theme()).isIn("hangingPiece", "fork", "mateIn1");
    }

    @Test
    void coreThemesFollowTheRating() {
        assertThat(TrainingPlanner.coreThemes(null)).extracting(TrainingPlanner.Theme::key)
                .containsExactly("hangingPiece", "fork", "mateIn1");
        assertThat(TrainingPlanner.coreThemes(1199)).extracting(TrainingPlanner.Theme::key)
                .containsExactly("hangingPiece", "fork", "mateIn1");
        assertThat(TrainingPlanner.coreThemes(1200)).extracting(TrainingPlanner.Theme::key)
                .containsExactly("fork", "pin", "mateIn2");
        assertThat(TrainingPlanner.coreThemes(1800)).extracting(TrainingPlanner.Theme::key)
                .containsExactly("discoveredAttack", "skewer", "defensiveMove");
    }

    private static DrillListItem drill(String id, String bestResult, int finished) {
        return new DrillListItem(id, id, "basic-mates", "8/8/8/8/8/8/8/8 w - - 0 1", "white", "win", "", bestResult,
                finished);
    }
}
