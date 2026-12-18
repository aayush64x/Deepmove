package app.deepmove.weaknesses;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.deepmove.engine.Eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// Each motif on small hand-built positions, with a case that must NOT be found next to each one.
// The player is White in every position; lines are given as the engine would store them (UCI).
class MotifDetectorTest {

    private static final Eval EQUAL = Eval.ofCentipawns(0);

    @Test
    void knightMovedWhereAPawnTakesItIsAHangingPiece() {
        // Ng3-e4?? and the d5 pawn takes it.
        List<MotifFinding> findings = detect("4k3/8/8/3p4/8/6N1/8/4K3 w - - 0 1", "g3e4",
                List.of(), List.of("d5e4", "e1e2", "e8e7"));

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.HANGING_PIECE, Motifs.CONFIRMED,
                "dxe4 wins your knight on e4"));
    }

    @Test
    void anEvenTradeIsNotAHangingPiece() {
        // Ne4 is taken by the black knight, but the f3 pawn takes back: nothing is lost.
        List<MotifFinding> findings = detect("4k3/8/8/2n5/8/5PN1/8/4K3 w - - 0 1", "g3e4",
                List.of(), List.of("c5e4", "f3e4", "e8e7"));

        assertThat(findings).isEmpty();
    }

    @Test
    void aDefendedPieceLostToASecondAttackerIsOnlyAPossibleHangingPiece() {
        // Ne4 is defended by the f3 bishop, but both black knights hit it: Ncxe4 Bxe4 Nxe4 wins a piece.
        // The first capture is knight for knight, so it is not clearly a hanging piece.
        List<MotifFinding> findings = detect("4k3/8/8/2n3n1/8/2N2B2/8/4K3 w - - 0 1", "c3e4",
                List.of(), List.of("c5e4", "f3e4", "g5e4", "e1e2"));

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.HANGING_PIECE, Motifs.POSSIBLE,
                "Ncxe4 takes your knight on e4 and wins material"));
    }

    @Test
    void aKnightCheckThatHitsKingAndRookIsAnAllowedFork() {
        List<MotifFinding> findings = detect("4k3/8/8/8/1n6/8/7P/R3K3 w - - 0 1", "h2h3",
                List.of(), List.of("b4c2", "e1d2", "c2a1", "d2c1"));

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.ALLOWED_FORK, Motifs.CONFIRMED,
                "Nc2+ forks your king and rook"));
    }

    @Test
    void aKnightThatAttacksOnlyOnePieceIsNoFork() {
        List<MotifFinding> findings = detect("4k3/8/8/8/1n6/8/7P/R2K4 w - - 0 1", "h2h3",
                List.of(), List.of("b4c2", "d1c2", "e8e7"));

        assertThat(findings).isEmpty();
    }

    @Test
    void aForkThatWinsNothingIsNotCounted() {
        // Ne3+ hits king and rook, but the f2 pawn takes the knight.
        List<MotifFinding> findings = detect("4k3/8/8/8/6n1/8/5P1P/3K1R2 w - - 0 1", "h2h3",
                List.of(), List.of("g4e3", "f2e3", "e8e7"));

        assertThat(findings).isEmpty();
    }

    @Test
    void notPlayingAWinningForkIsAMissedFork() {
        List<MotifFinding> findings = detect("r3k3/8/8/1N6/8/8/7P/4K3 w - - 0 1", "h2h3",
                List.of("b5c7", "e8d7", "c7a8", "d7c8"), List.of());

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.MISSED_FORK, Motifs.CONFIRMED,
                "Nc7+ would have forked the king and rook"));
    }

    @Test
    void playingTheForkItselfIsNoMissedFork() {
        List<MotifFinding> findings = detect("r3k3/8/8/1N6/8/8/7P/4K3 w - - 0 1", "b5c7",
                List.of("b5c7", "e8d7", "c7a8", "d7c8"), List.of());

        assertThat(findings).isEmpty();
    }

    @Test
    void notTakingAnUndefendedQueenIsAMissedCapture() {
        List<MotifFinding> findings = detect("4k3/8/8/3q4/8/2N5/7P/4K3 w - - 0 1", "h2h3",
                List.of("c3d5", "e8d7", "e1e2", "d7d6"), List.of());

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.MISSED_CAPTURE, Motifs.CONFIRMED,
                "Nxd5 would have won the queen on d5"));
    }

    @Test
    void notTakingADefendedKnightIsNoMissedCapture() {
        // The best line still wins material later, but taking the defended knight is no free piece.
        List<MotifFinding> findings = detect("4k3/8/4p3/3n4/8/2N5/7P/4K3 w - - 0 1", "h2h3",
                List.of("c3d5", "e6d5", "e1e2", "e8e7"), List.of());

        assertThat(findings).isEmpty();
    }

    @Test
    void takingThePieceWithAnotherPieceIsNoMissedCapture() {
        // Both the knight and the bishop can take the queen; taking it with the bishop is still taking it.
        List<MotifFinding> findings = detect("4k3/8/8/3q4/8/2N1B3/8/4K3 w - - 0 1", "e3d5",
                List.of("c3d5", "e8d7", "e1e2", "d7d6"), List.of());

        assertThat(findings).isEmpty();
    }

    @Test
    void aRookLostOnTheWayToMateCountsOnlyAsAllowedMate() {
        // The reply takes the rook with mate: that is one allowed mate, not also a hanging piece.
        List<MotifFinding> findings = detect("4r1k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", "e1e2",
                EQUAL, Eval.ofMate(-1), List.of(), List.of("e8e2"), List.of());

        assertThat(findings).extracting(MotifFinding::motif).containsExactly(Motifs.ALLOWED_MATE);
    }

    @Test
    void walkingIntoAShortMateIsAConfirmedAllowedMate() {
        List<MotifFinding> findings = detect("6k1/5ppp/8/8/8/8/5PPP/6K1 w - - 0 1", "g1f1",
                EQUAL, Eval.ofMate(-1), List.of(), List.of(), List.of());

        assertThat(findings).extracting(MotifFinding::motif, MotifFinding::confidence)
                .containsExactly(tuple(Motifs.ALLOWED_MATE, Motifs.CONFIRMED));
    }

    @Test
    void aLongEngineMateIsOnlyAPossibleAllowedMate() {
        List<MotifFinding> findings = detect("6k1/5ppp/8/8/8/8/5PPP/6K1 w - - 0 1", "g1f1",
                EQUAL, Eval.ofMate(-7), List.of(), List.of(), List.of());

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.ALLOWED_MATE, Motifs.POSSIBLE,
                "This allows mate in 7"));
    }

    @Test
    void aMateThatWasAlreadyComingWasNotAllowedByThisMove() {
        List<MotifFinding> findings = detect("6k1/5ppp/8/8/8/8/5PPP/6K1 w - - 0 1", "g1f1",
                Eval.ofMate(-3), Eval.ofMate(-2), List.of(), List.of(), List.of());

        assertThat(findings).isEmpty();
    }

    @Test
    void theMissedMateFlagGivesAMissedMate() {
        List<MotifFinding> findings = detect("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", "g1f1",
                Eval.ofMate(1), EQUAL, List.of("a1a8"), List.of(), List.of("missed_mate"));

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.MISSED_MATE, Motifs.CONFIRMED,
                "You had mate in 1 with Ra8#"));
    }

    @Test
    void noMissedMateWithoutTheFlag() {
        List<MotifFinding> findings = detect("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", "g1f1",
                Eval.ofMate(1), EQUAL, List.of("a1a8"), List.of(), List.of());

        assertThat(findings).isEmpty();
    }

    @Test
    void aBishopPinningAKnightToTheKingIsAPossiblePin() {
        List<MotifFinding> findings = detect("4kb2/8/8/8/8/2N5/7P/4K3 w - - 0 1", "h2h3",
                List.of(), List.of("f8b4", "h3h4", "e8e7"));

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.ALLOWED_PIN, Motifs.POSSIBLE,
                "Bb4 pins your knight on c3 to your king"));
    }

    @Test
    void aPinnedPieceThatCanTakeThePinnerIsNoPin() {
        // The pinned piece is a bishop: it can simply take the bishop on b4.
        List<MotifFinding> findings = detect("4kb2/8/8/8/8/2B5/7P/4K3 w - - 0 1", "h2h3",
                List.of(), List.of("f8b4", "c3b4", "e8e7"));

        assertThat(findings).isEmpty();
    }

    @Test
    void aQueenLinedUpWithTheOtherQueenIsNoPin() {
        // Qd6 "pins" the d2 knight to the d1 queen, but moving the knight only trades queens.
        List<MotifFinding> findings = detect("3qk3/8/8/8/8/8/3N3P/3QK3 w - - 0 1", "h2h3",
                List.of(), List.of("d8d6", "h3h4", "e8e7"));

        assertThat(findings).isEmpty();
    }

    @Test
    void aRookPinningAKnightToTheQueenIsAPossiblePin() {
        List<MotifFinding> findings = detect("3rk3/8/8/8/8/8/3N3P/3QK3 w - - 0 1", "h2h3",
                List.of(), List.of("d8d6", "h3h4", "e8e7"));

        assertThat(findings).containsExactly(new MotifFinding(10, Motifs.ALLOWED_PIN, Motifs.POSSIBLE,
                "Rd6 pins your knight on d2 to your queen"));
    }

    @Test
    void aPinnedPawnIsNotCounted() {
        List<MotifFinding> findings = detect("4kb2/8/8/8/8/2P5/7P/4K3 w - - 0 1", "h2h3",
                List.of(), List.of("f8b4", "h3h4", "e8e7"));

        assertThat(findings).isEmpty();
    }

    @Test
    void aBadEngineLineIsIgnoredInsteadOfFailing() {
        List<MotifFinding> findings = detect("4k3/8/8/3p4/8/6N1/8/4K3 w - - 0 1", "g3e4",
                List.of("a1a8"), List.of("h7h1"));

        assertThat(findings).isEmpty();
    }

    @Test
    void worksForBlackToo() {
        // Mirror of the first test: Black's Ng6-e5?? is taken by the d4 pawn.
        MistakeToScan mistake = new MistakeToScan(11, "4k3/8/6n1/8/3P4/8/8/4K3 b - - 0 1", "g6e5", false,
                List.of(), List.of("d4e5", "e8e7", "e1e2"), EQUAL, EQUAL, List.of());

        assertThat(MotifDetector.detect(mistake)).containsExactly(new MotifFinding(11, Motifs.HANGING_PIECE,
                Motifs.CONFIRMED, "dxe5 wins your knight on e5"));
    }

    private static List<MotifFinding> detect(String fen, String played, List<String> bestLine, List<String> replyLine) {
        return detect(fen, played, EQUAL, EQUAL, bestLine, replyLine, List.of());
    }

    private static List<MotifFinding> detect(String fen, String played, Eval before, Eval after,
            List<String> bestLine, List<String> replyLine, List<String> flags) {
        return MotifDetector.detect(new MistakeToScan(10, fen, played, true, bestLine, replyLine, before, after, flags));
    }
}
