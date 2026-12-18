package app.deepmove.classification;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.deepmove.engine.Eval;

import static org.assertj.core.api.Assertions.assertThat;

// The rules from docs/contracts/slice-2.md, one test per rule. Evals are from White's point of view,
// as they are stored. Expected win % values were worked out with the contract's formula.
class MoveClassifierTest {

    private static final ClassifierSettings DEFAULT_SETTINGS = new ClassifierSettings(1, 5, 10, 20, 97);

    private final MoveClassifier classifier = new MoveClassifier(DEFAULT_SETTINGS);

    @Test
    void normalLossIsLabelledByThresholds() {
        // White goes from 0.00 to -1.00: 50.0% -> 40.9%, a loss of 9.1 points = inaccuracy.
        MoveClassification result = classifyOne(
                new ClassifierPly(1, true, "a2a3", "e2e4", cp(0), cp(-100)));

        assertThat(result.winBefore()).isEqualTo(50.0);
        assertThat(result.winAfter()).isEqualTo(40.9);
        assertThat(result.winLoss()).isEqualTo(9.1);
        assertThat(result.label()).isEqualTo("inaccuracy");
        assertThat(result.flags()).isEmpty();
    }

    @Test
    void blackMoverSeesTheEvalFlipped() {
        // Black to move at 0.00, after the move White is +4.00: Black's win % goes 50.0 -> 18.7.
        MoveClassification result = classifyOne(
                new ClassifierPly(2, false, "f7f6", "e7e5", cp(0), cp(400)));

        assertThat(result.winBefore()).isEqualTo(50.0);
        assertThat(result.winAfter()).isEqualTo(18.7);
        assertThat(result.winLoss()).isEqualTo(31.3);
        assertThat(result.label()).isEqualTo("blunder");
    }

    @Test
    void smallLossIsGoodAndNoLossIsBest() {
        MoveClassification small = classifyOne(new ClassifierPly(1, true, "a2a3", "e2e4", cp(0), cp(-30)));
        assertThat(small.winLoss()).isEqualTo(2.8);
        assertThat(small.label()).isEqualTo("good");

        // The eval went up: no loss, even though it was not the engine's move.
        MoveClassification gain = classifyOne(new ClassifierPly(1, true, "a2a3", "e2e4", cp(0), cp(20)));
        assertThat(gain.winLoss()).isEqualTo(0.0);
        assertThat(gain.label()).isEqualTo("best");
    }

    @Test
    void playingTheBestMoveCostsNothing() {
        // The deeper search after the move came out lower, but the engine's own move is never penalised.
        MoveClassification result = classifyOne(
                new ClassifierPly(1, true, "e2e4", "e2e4", cp(0), cp(-100)));

        assertThat(result.winLoss()).isEqualTo(0.0);
        assertThat(result.label()).isEqualTo("best");
        assertThat(result.winAfter()).isEqualTo(40.9);
    }

    @Test
    void keepingAForcedMateIsBest() {
        // White mates in 3 before and in 2 after: 100% -> 100%.
        MoveClassification result = classifyOne(
                new ClassifierPly(1, true, "d1h5", "d1f3", mate(3), mate(2)));

        assertThat(result.winBefore()).isEqualTo(100.0);
        assertThat(result.winAfter()).isEqualTo(100.0);
        assertThat(result.label()).isEqualTo("best");
        assertThat(result.flags()).isEmpty();
    }

    @Test
    void deliveringCheckmateIsBest() {
        // Black mates: after the move White is to move and checkmated, stored as mate 0.
        MoveClassification result = classifyOne(
                new ClassifierPly(4, false, "d8h4", "d8h4", mate(-1), mate(0)));

        assertThat(result.winBefore()).isEqualTo(100.0);
        assertThat(result.winAfter()).isEqualTo(100.0);
        assertThat(result.label()).isEqualTo("best");
        assertThat(result.flags()).isEmpty();
    }

    @Test
    void missingAForcedMateIsFlagged() {
        // White had mate in 2 and played a move that only keeps +5.00 (86.3%).
        MoveClassification result = classifyOne(
                new ClassifierPly(1, true, "a2a3", "d1h5", mate(2), cp(500)));

        assertThat(result.winLoss()).isEqualTo(13.7);
        assertThat(result.label()).isEqualTo("mistake");
        assertThat(result.flags()).containsExactly("missed_mate");
    }

    @Test
    void allowingMateIsABlunder() {
        // An equal position, and the move lets Black mate in 1.
        MoveClassification result = classifyOne(
                new ClassifierPly(1, true, "f2f3", "e2e4", cp(0), mate(-1)));

        assertThat(result.winAfter()).isEqualTo(0.0);
        assertThat(result.label()).isEqualTo("blunder");
    }

    @Test
    void turningOwnMateIntoMateAgainstIsAlwaysABlunder() {
        // Black had mate in 3 (negative = Black mates) and now White mates in 1.
        MoveClassification result = classifyOne(
                new ClassifierPly(6, false, "a7a6", "d8h4", mate(-3), mate(1)));

        assertThat(result.label()).isEqualTo("blunder");
        assertThat(result.flags()).containsExactly("missed_mate");
    }

    @Test
    void lossInADecidedPositionIsAtMostAnInaccuracy() {
        // Tight thresholds so the loss alone would be a blunder: 97.5% -> 90.1% is 7.4 points.
        MoveClassifier strict = new MoveClassifier(new ClassifierSettings(1, 2, 4, 6, 90));

        MoveClassification stillWon = strict.classify(List.of(
                new ClassifierPly(1, true, "a2a3", "d1h5", cp(1000), cp(600)))).get(0);
        assertThat(stillWon.winLoss()).isEqualTo(7.4);
        assertThat(stillWon.label()).isEqualTo("inaccuracy");

        // The other way round: White was lost before and is still lost after.
        MoveClassification stillLost = strict.classify(List.of(
                new ClassifierPly(1, true, "a2a3", "d1h5", cp(-600), cp(-1000)))).get(0);
        assertThat(stillLost.winBefore()).isEqualTo(9.9);
        assertThat(stillLost.winAfter()).isEqualTo(2.5);
        assertThat(stillLost.label()).isEqualTo("inaccuracy");

        // Leaving the decided zone is not capped: 97.5% -> 75.1%.
        MoveClassification thrownAway = strict.classify(List.of(
                new ClassifierPly(1, true, "a2a3", "d1h5", cp(1000), cp(300)))).get(0);
        assertThat(thrownAway.label()).isEqualTo("blunder");
    }

    @Test
    void givingBackTheOpponentsBlunderIsAMissedWin() {
        List<MoveClassification> results = classifier.classify(List.of(
                // White blunders: 0.00 -> -4.00, loss 31.3.
                new ClassifierPly(1, true, "f2f3", "e2e4", cp(0), cp(-400)),
                // Black gives it all back: Black's 81.3% -> 50.0%, loss 31.3 >= half of 31.3.
                new ClassifierPly(2, false, "a7a6", "d8h4", cp(-400), cp(0))));

        assertThat(results.get(0).label()).isEqualTo("blunder");
        assertThat(results.get(0).flags()).isEmpty();
        assertThat(results.get(1).label()).isEqualTo("blunder");
        assertThat(results.get(1).flags()).containsExactly("missed_win");
    }

    @Test
    void smallSlipAfterOpponentsBlunderIsNotAMissedWin() {
        List<MoveClassification> results = classifier.classify(List.of(
                new ClassifierPly(1, true, "f2f3", "e2e4", cp(0), cp(-400)),
                // Black slips from 81.3% to 75.1%: an inaccuracy (6.2), but less than half of 31.3.
                new ClassifierPly(2, false, "a7a6", "d8h4", cp(-400), cp(-300))));

        assertThat(results.get(1).label()).isEqualTo("inaccuracy");
        assertThat(results.get(1).flags()).isEmpty();
    }

    @Test
    void winPercentReadsMateZeroBySideToMove() {
        // Mate 0 = the side to move is checkmated.
        assertThat(MoveClassifier.winPercentForMover(mate(0), true, true)).isEqualTo(0.0);
        assertThat(MoveClassifier.winPercentForMover(mate(0), true, false)).isEqualTo(100.0);
        // cp is clamped to +-1000 first.
        assertThat(MoveClassifier.winPercentForMover(cp(5000), true, true))
                .isEqualTo(MoveClassifier.winPercentForMover(cp(1000), true, true));
    }

    private MoveClassification classifyOne(ClassifierPly ply) {
        return classifier.classify(List.of(ply)).get(0);
    }

    private static Eval cp(int centipawns) {
        return Eval.ofCentipawns(centipawns);
    }

    private static Eval mate(int moves) {
        return Eval.ofMate(moves);
    }
}
