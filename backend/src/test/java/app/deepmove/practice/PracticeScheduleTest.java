package app.deepmove.practice;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.deepmove.practice.PracticeSchedule.Attempt;
import app.deepmove.practice.PracticeSchedule.Review;

import static org.assertj.core.api.Assertions.assertThat;

class PracticeScheduleTest {

    private static final LocalDate DAY_1 = LocalDate.of(2026, 12, 1);

    @Test
    void neverTriedIsNewWithoutADueDate() {
        Review review = PracticeSchedule.review(List.of(), DAY_1);

        assertThat(review.status()).isEqualTo(PracticeSchedule.NEW);
        assertThat(review.box()).isZero();
        assertThat(review.dueOn()).isNull();
    }

    @Test
    void aMissIsDueTheNextDay() {
        Review review = PracticeSchedule.review(List.of(new Attempt(DAY_1, "miss")), DAY_1);

        assertThat(review.box()).isZero();
        assertThat(review.dueOn()).isEqualTo(DAY_1.plusDays(1));
        assertThat(review.status()).isEqualTo(PracticeSchedule.LATER);
        assertThat(PracticeSchedule.review(List.of(new Attempt(DAY_1, "miss")), DAY_1.plusDays(1)).status())
                .isEqualTo(PracticeSchedule.DUE);
    }

    @Test
    void correctTriesMoveUpTheBoxesAndWaitLongerEachTime() {
        // Each try on the day it was due: 2, 4, 8 and 16 days, and box 4 stays at 16.
        List<Attempt> attempts = List.of(
                new Attempt(DAY_1, "best"),
                new Attempt(DAY_1.plusDays(2), "good"),
                new Attempt(DAY_1.plusDays(6), "best"),
                new Attempt(DAY_1.plusDays(14), "best"),
                new Attempt(DAY_1.plusDays(30), "best"));

        assertThat(PracticeSchedule.review(attempts.subList(0, 1), DAY_1).dueOn()).isEqualTo(DAY_1.plusDays(2));
        assertThat(PracticeSchedule.review(attempts.subList(0, 2), DAY_1).dueOn()).isEqualTo(DAY_1.plusDays(6));
        assertThat(PracticeSchedule.review(attempts.subList(0, 3), DAY_1).dueOn()).isEqualTo(DAY_1.plusDays(14));
        assertThat(PracticeSchedule.review(attempts.subList(0, 4), DAY_1).dueOn()).isEqualTo(DAY_1.plusDays(30));
        Review last = PracticeSchedule.review(attempts, DAY_1);
        assertThat(last.box()).isEqualTo(4);
        assertThat(last.dueOn()).isEqualTo(DAY_1.plusDays(46));
        assertThat(last.lastCorrect()).isTrue();
        assertThat(last.lastCountedOn()).isEqualTo(DAY_1.plusDays(30));
    }

    @Test
    void aMissSendsItBackToTheFirstBox() {
        List<Attempt> attempts = List.of(
                new Attempt(DAY_1, "best"),
                new Attempt(DAY_1.plusDays(2), "best"),
                new Attempt(DAY_1.plusDays(6), "miss"));

        Review review = PracticeSchedule.review(attempts, DAY_1.plusDays(7));

        assertThat(review.box()).isZero();
        assertThat(review.dueOn()).isEqualTo(DAY_1.plusDays(7));
        assertThat(review.status()).isEqualTo(PracticeSchedule.DUE);
        assertThat(review.lastCorrect()).isFalse();
    }

    @Test
    void onlyTheFirstTryOfADayCounts() {
        // Missed, then found it after seeing the answer: still a miss for the schedule.
        List<Attempt> attempts = List.of(new Attempt(DAY_1, "miss"), new Attempt(DAY_1, "best"));

        Review review = PracticeSchedule.review(attempts, DAY_1);

        assertThat(review.box()).isZero();
        assertThat(review.dueOn()).isEqualTo(DAY_1.plusDays(1));
        assertThat(review.lastCorrect()).isFalse();
    }
}
