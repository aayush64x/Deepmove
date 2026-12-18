package app.deepmove.practice;

import org.junit.jupiter.api.Test;

import app.deepmove.engine.Eval;

import static org.assertj.core.api.Assertions.assertThat;

// The good/miss math, without Stockfish. Threshold 5 like deepmove.classifier.inaccuracy.
class PracticeJudgeTest {

    private static final double INACCURACY = 5;

    @Test
    void aSmallLossIsGood() {
        // +20 cp for White is 51.8 % for White: 55.0 - 51.8 = 3.2.
        PracticeJudge.Verdict verdict = PracticeJudge.judge(55.0, Eval.ofCentipawns(20), true, INACCURACY);
        assertThat(verdict.result()).isEqualTo("good");
        assertThat(verdict.winLoss()).isEqualTo(3.2);
    }

    @Test
    void aLossOfAtLeastTheInaccuracyThresholdIsAMiss() {
        // -200 cp for White is 32.4 %: 55.0 - 32.4 = 22.6.
        PracticeJudge.Verdict verdict = PracticeJudge.judge(55.0, Eval.ofCentipawns(-200), true, INACCURACY);
        assertThat(verdict.result()).isEqualTo("miss");
        assertThat(verdict.winLoss()).isEqualTo(22.6);

        // Exactly the threshold is no longer good (the classifier calls it an inaccuracy).
        PracticeJudge.Verdict atThreshold = PracticeJudge.judge(55.0, Eval.ofCentipawns(0), true, INACCURACY);
        assertThat(atThreshold.winLoss()).isEqualTo(5.0);
        assertThat(atThreshold.result()).isEqualTo("miss");
    }

    @Test
    void theEvalIsTurnedToThePlayersPointOfView() {
        // +200 cp for White is bad news for a player with Black: 32.4 %.
        PracticeJudge.Verdict verdict = PracticeJudge.judge(55.0, Eval.ofCentipawns(200), false, INACCURACY);
        assertThat(verdict.winLoss()).isEqualTo(22.6);
        assertThat(verdict.result()).isEqualTo("miss");
    }

    @Test
    void doingBetterThanBeforeLosesNothing() {
        PracticeJudge.Verdict verdict = PracticeJudge.judge(40.0, Eval.ofCentipawns(200), true, INACCURACY);
        assertThat(verdict.winLoss()).isEqualTo(0.0);
        assertThat(verdict.result()).isEqualTo("good");
    }

    @Test
    void mateZeroAfterTheTryMeansThePlayerDeliveredMate() {
        // The opponent is to move after the try, so "mate 0" is the opponent being checkmated.
        assertThat(PracticeJudge.judge(90.0, Eval.ofMate(0), true, INACCURACY).winLoss()).isEqualTo(0.0);
        assertThat(PracticeJudge.judge(90.0, Eval.ofMate(0), false, INACCURACY).winLoss()).isEqualTo(0.0);
    }

    @Test
    void allowingAForcedMateLosesEverything() {
        // Black mates in 3: 0 % for White.
        PracticeJudge.Verdict verdict = PracticeJudge.judge(60.0, Eval.ofMate(-3), true, INACCURACY);
        assertThat(verdict.winLoss()).isEqualTo(60.0);
        assertThat(verdict.result()).isEqualTo("miss");
    }
}
