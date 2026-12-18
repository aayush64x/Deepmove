package app.deepmove.weaknesses;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Builds the weakness profile from the stored findings (rules in docs/contracts/weaknesses.md).
// A pure function, so the counting and trend rules are easy to test.
final class WeaknessProfile {

    static final int RECENT_GAMES = 10;
    static final int MAX_EXAMPLES = 5;
    // "Recurring" needs this much evidence; less is "too early to tell" (PRD 3.5).
    static final int RECURRING_MIN_OCCURRENCES = 3;
    static final int RECURRING_MIN_GAMES = 2;
    // A trend needs at least this many games before the recent window.
    static final int TREND_MIN_OLDER_GAMES = 5;
    static final double TREND_MIN_DIFFERENCE = 0.1;

    static final String RECURRING = "recurring";
    static final String TOO_EARLY = "too_early";
    static final String NOT_SEEN = "not_seen";

    private WeaknessProfile() {
    }

    // `scannedGames` and `findings` newest game first.
    static WeaknessesResponse build(long gamesAnalyzed, List<ScannedGame> scannedGames, List<ProfileFinding> findings) {
        int recentGames = Math.min(RECENT_GAMES, scannedGames.size());
        Set<Long> recentGameIds = new HashSet<>();
        for (ScannedGame game : scannedGames.subList(0, recentGames)) {
            recentGameIds.add(game.gameId());
        }
        int olderGames = scannedGames.size() - recentGames;

        List<MotifSummary> motifs = new ArrayList<>();
        for (String motif : Motifs.ALL) {
            List<ProfileFinding> ofMotif = findings.stream().filter(finding -> finding.motif().equals(motif)).toList();
            motifs.add(summarize(motif, ofMotif, scannedGames.size(), recentGames, olderGames, recentGameIds));
        }
        motifs.sort(Comparator
                .comparingInt((MotifSummary summary) -> statusRank(summary.status()))
                .thenComparing(Comparator.comparingInt(MotifSummary::occurrences).reversed())
                .thenComparingInt(summary -> Motifs.ALL.indexOf(summary.motif())));

        return new WeaknessesResponse(MotifDetector.VERSION, gamesAnalyzed, scannedGames.size(), recentGames, motifs);
    }

    private static MotifSummary summarize(String motif, List<ProfileFinding> findings, int scannedGames,
            int recentGames, int olderGames, Set<Long> recentGameIds) {
        int occurrences = findings.size();
        int confirmed = (int) findings.stream().filter(finding -> finding.confidence().equals(Motifs.CONFIRMED)).count();
        int games = (int) findings.stream().map(ProfileFinding::gameId).distinct().count();
        int recentOccurrences = (int) findings.stream().filter(finding -> recentGameIds.contains(finding.gameId())).count();
        int olderOccurrences = occurrences - recentOccurrences;

        String status = occurrences == 0 ? NOT_SEEN
                : occurrences >= RECURRING_MIN_OCCURRENCES && games >= RECURRING_MIN_GAMES ? RECURRING
                : TOO_EARLY;

        double recentRate = rate(recentOccurrences, recentGames);
        Double olderRate = olderGames == 0 ? null : rate(olderOccurrences, olderGames);
        String trend = status.equals(RECURRING) && olderGames >= TREND_MIN_OLDER_GAMES
                ? trend(recentRate, olderRate, olderOccurrences)
                : null;

        List<MotifExample> examples = findings.stream().limit(MAX_EXAMPLES).map(WeaknessProfile::example).toList();

        return new MotifSummary(
                motif,
                status,
                occurrences,
                confirmed,
                occurrences - confirmed,
                occurrences == 0 ? null : confirmed * 2 >= occurrences ? Motifs.CONFIRMED : Motifs.POSSIBLE,
                games,
                round(rate(occurrences, scannedGames), 2),
                round(recentRate, 2),
                olderRate == null ? null : round(olderRate, 2),
                trend,
                occurrences == 0 ? null : round(findings.stream().mapToDouble(ProfileFinding::winLoss).average().orElse(0), 1),
                occurrences == 0 ? null : findings.get(findings.size() - 1).playedAt(),
                occurrences == 0 ? null : findings.get(0).playedAt(),
                examples);
    }

    private static String trend(double recentRate, double olderRate, int olderOccurrences) {
        if (olderOccurrences == 0) {
            return "new";
        }
        if (recentRate <= olderRate * 2 / 3 && olderRate - recentRate >= TREND_MIN_DIFFERENCE) {
            return "improving";
        }
        if (recentRate >= olderRate * 1.5 && recentRate - olderRate >= TREND_MIN_DIFFERENCE) {
            return "worsening";
        }
        return "steady";
    }

    private static MotifExample example(ProfileFinding finding) {
        return new MotifExample(
                finding.gameId(),
                finding.ply(),
                (finding.ply() + 1) / 2,
                finding.color(),
                finding.san(),
                finding.label(),
                finding.confidence(),
                finding.detail(),
                finding.playedAt(),
                finding.opponentUsername());
    }

    private static int statusRank(String status) {
        return switch (status) {
            case RECURRING -> 0;
            case TOO_EARLY -> 1;
            default -> 2;
        };
    }

    private static double rate(int occurrences, int games) {
        return games == 0 ? 0 : (double) occurrences / games;
    }

    // Half up, like the other pages.
    private static double round(double value, int decimals) {
        return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }
}
