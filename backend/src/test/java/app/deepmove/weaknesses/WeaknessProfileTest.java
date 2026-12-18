package app.deepmove.weaknesses;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// The counting and trend rules of the weakness profile, on 20 scanned games: games 20..11 are the
// recent window (newest first), games 10..1 the older ones.
class WeaknessProfileTest {

    private static final Instant DAY_ONE = Instant.parse("2026-11-01T19:00:00Z");

    @Test
    void fewerRecentFindingsIsImproving() {
        MotifSummary summary = hangingPieces(List.of(20), List.of(1, 2, 3, 4, 5));

        assertThat(summary.status()).isEqualTo("recurring");
        assertThat(summary.recentRatePerGame()).isEqualTo(0.1);
        assertThat(summary.olderRatePerGame()).isEqualTo(0.5);
        assertThat(summary.ratePerGame()).isEqualTo(0.3);
        assertThat(summary.trend()).isEqualTo("improving");
    }

    @Test
    void moreRecentFindingsIsWorsening() {
        assertThat(hangingPieces(List.of(20, 19, 18, 17), List.of(1)).trend()).isEqualTo("worsening");
    }

    @Test
    void aboutTheSameIsSteady() {
        assertThat(hangingPieces(List.of(20, 19), List.of(1, 2)).trend()).isEqualTo("steady");
    }

    @Test
    void onlyRecentFindingsIsNew() {
        assertThat(hangingPieces(List.of(20, 19, 18), List.of()).trend()).isEqualTo("new");
    }

    @Test
    void twoFindingsAreTooEarlyToTell() {
        MotifSummary summary = hangingPieces(List.of(20), List.of(1));

        assertThat(summary.status()).isEqualTo("too_early");
        assertThat(summary.trend()).isNull();
    }

    @Test
    void threeFindingsInOneGameAreTooEarlyToTell() {
        MotifSummary summary = hangingPieces(List.of(20, 20, 20), List.of());

        assertThat(summary.status()).isEqualTo("too_early");
        assertThat(summary.games()).isEqualTo(1);
    }

    @Test
    void examplesAreTheFiveNewest() {
        MotifSummary summary = hangingPieces(List.of(20, 19, 18, 17, 16, 15), List.of());

        assertThat(summary.examples()).extracting(MotifExample::gameId).containsExactly(20L, 19L, 18L, 17L, 16L);
        assertThat(summary.firstSeen()).isEqualTo(day(15));
        assertThat(summary.lastSeen()).isEqualTo(day(20));
    }

    @Test
    void recurringMotifsComeFirst() {
        List<ProfileFinding> findings = new ArrayList<>();
        findings.add(finding(20, Motifs.MISSED_MATE));
        for (int game : List.of(19, 18, 17)) {
            findings.add(finding(game, Motifs.ALLOWED_PIN));
        }

        List<String> order = WeaknessProfile.build(20, games(), findings).motifs().stream().map(MotifSummary::motif).toList();

        assertThat(order).startsWith(Motifs.ALLOWED_PIN, Motifs.MISSED_MATE, Motifs.HANGING_PIECE);
    }

    // The hanging_piece summary for findings in the given recent and older games.
    private static MotifSummary hangingPieces(List<Integer> recentGames, List<Integer> olderGames) {
        List<ProfileFinding> findings = new ArrayList<>();
        for (int game : recentGames) {
            findings.add(finding(game, Motifs.HANGING_PIECE));
        }
        for (int game : olderGames.reversed()) {
            findings.add(finding(game, Motifs.HANGING_PIECE));
        }
        return WeaknessProfile.build(20, games(), findings).motifs().stream()
                .filter(summary -> summary.motif().equals(Motifs.HANGING_PIECE))
                .findFirst().orElseThrow();
    }

    private static List<ScannedGame> games() {
        List<ScannedGame> games = new ArrayList<>();
        for (int game = 20; game >= 1; game--) {
            games.add(new ScannedGame(game, day(game)));
        }
        return games;
    }

    private static ProfileFinding finding(int game, String motif) {
        return new ProfileFinding(game, 21, motif, Motifs.CONFIRMED, "detail", "Nd5", "white", "blunder", 25.0,
                day(game), "someone");
    }

    private static Instant day(int game) {
        return DAY_ONE.plus(game - 1, ChronoUnit.DAYS);
    }
}
