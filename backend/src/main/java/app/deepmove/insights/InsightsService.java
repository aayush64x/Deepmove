package app.deepmove.insights;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import app.deepmove.insights.InsightsResponse.ColorInsight;
import app.deepmove.insights.InsightsResponse.OpeningInsight;
import app.deepmove.insights.InsightsResponse.PhaseInsight;
import app.deepmove.insights.InsightsResponse.ReasonCount;
import app.deepmove.insights.InsightsResponse.ResultReasons;
import app.deepmove.insights.InsightsResponse.TimeOfDayInsight;

// Builds GET /api/insights (docs/contracts/insights.md). Loads the games and the player's analyzed
// moves once and groups them here: a personal game collection is small.
@Service
public class InsightsService {

    static final String OTHER_OPENING = "Other";
    // Opening families (docs/contracts/openings.md) played fewer times than this are grouped under "Other".
    static final int MIN_GAMES_PER_OPENING = 2;

    private final InsightsRepository insightsRepository;
    private final ZoneId timeZone;

    public InsightsService(
            InsightsRepository insightsRepository,
            @Value("${deepmove.insights.time-zone:America/Chicago}") String timeZone) {
        this.insightsRepository = insightsRepository;
        this.timeZone = ZoneId.of(timeZone);
    }

    public InsightsResponse getInsights() {
        List<InsightsGame> games = insightsRepository.findGames();
        int gamesAnalyzed = (int) games.stream().filter(InsightsGame::analyzed).count();

        return new InsightsResponse(
                games.size(),
                gamesAnalyzed,
                timeZone.getId(),
                byColor(games),
                byOpening(games),
                byPhase(insightsRepository.findPlayerMoves()),
                byTimeOfDay(games),
                byResultReason(games));
    }

    private static List<ColorInsight> byColor(List<InsightsGame> games) {
        List<ColorInsight> rows = new ArrayList<>();
        for (String color : List.of("white", "black")) {
            GameTally tally = new GameTally();
            games.stream().filter(game -> game.playerColor().equals(color)).forEach(tally::add);
            rows.add(new ColorInsight(color, tally.games, tally.wins, tally.losses, tally.draws,
                    tally.winRate(), tally.analyzedGames, tally.blundersPerGame()));
        }
        return rows;
    }

    private static List<OpeningInsight> byOpening(List<InsightsGame> games) {
        Map<String, List<InsightsGame>> gamesByName = new TreeMap<>();
        for (InsightsGame game : games) {
            String name = game.openingFamily() == null ? OTHER_OPENING : game.openingFamily();
            gamesByName.computeIfAbsent(name, key -> new ArrayList<>()).add(game);
        }

        Map<String, GameTally> tallies = new TreeMap<>();
        GameTally other = new GameTally();
        gamesByName.forEach((name, openingGames) -> {
            boolean rare = openingGames.size() < MIN_GAMES_PER_OPENING || name.equals(OTHER_OPENING);
            GameTally tally = rare ? other : tallies.computeIfAbsent(name, key -> new GameTally());
            openingGames.forEach(tally::add);
        });

        List<OpeningInsight> rows = new ArrayList<>();
        tallies.forEach((name, tally) -> rows.add(openingRow(name, tally)));
        // Stable sort: equal counts keep the TreeMap's name order.
        rows.sort(Comparator.comparingInt(OpeningInsight::games).reversed());
        if (other.games > 0) {
            rows.add(openingRow(OTHER_OPENING, other));
        }
        return rows;
    }

    private static OpeningInsight openingRow(String name, GameTally tally) {
        return new OpeningInsight(name, tally.games, tally.wins, tally.losses, tally.draws,
                tally.winRate(), tally.analyzedGames, tally.averageWinLossPerMove());
    }

    private static List<PhaseInsight> byPhase(List<InsightsMove> moves) {
        List<PhaseInsight> rows = new ArrayList<>();
        for (GamePhase phase : GamePhase.values()) {
            int count = 0;
            double totalWinLoss = 0;
            int blunders = 0;
            int mistakes = 0;
            for (InsightsMove move : moves) {
                if (GamePhase.of(move.ply(), move.fenBefore()) != phase) {
                    continue;
                }
                count++;
                totalWinLoss += move.winLoss();
                if (move.label().equals("blunder")) {
                    blunders++;
                } else if (move.label().equals("mistake")) {
                    mistakes++;
                }
            }
            Double average = count == 0 ? null : GameTally.round(totalWinLoss / count);
            rows.add(new PhaseInsight(phase.jsonName(), count, average, blunders, mistakes));
        }
        return rows;
    }

    private List<TimeOfDayInsight> byTimeOfDay(List<InsightsGame> games) {
        Map<String, GameTally> tallies = new LinkedHashMap<>();
        for (String period : List.of("morning", "afternoon", "evening", "night")) {
            tallies.put(period, new GameTally());
        }
        for (InsightsGame game : games) {
            int hour = game.playedAt().atZone(timeZone).getHour();
            tallies.get(periodOf(hour)).add(game);
        }

        List<TimeOfDayInsight> rows = new ArrayList<>();
        tallies.forEach((period, tally) -> rows.add(new TimeOfDayInsight(period, tally.games, tally.wins,
                tally.losses, tally.draws, tally.winRate(), tally.analyzedGames, tally.blundersPerGame())));
        return rows;
    }

    static String periodOf(int hour) {
        if (hour < 6) {
            return "night";
        }
        if (hour < 12) {
            return "morning";
        }
        if (hour < 18) {
            return "afternoon";
        }
        return "evening";
    }

    private static ResultReasons byResultReason(List<InsightsGame> games) {
        return new ResultReasons(reasonCounts(games, "win"), reasonCounts(games, "loss"), reasonCounts(games, "draw"));
    }

    // Most games first, then by reason.
    private static List<ReasonCount> reasonCounts(List<InsightsGame> games, String result) {
        Map<String, Integer> counts = new TreeMap<>();
        for (InsightsGame game : games) {
            if (game.result().equals(result)) {
                String reason = game.resultReason() == null ? "unknown" : game.resultReason();
                counts.merge(reason, 1, Integer::sum);
            }
        }
        List<ReasonCount> rows = new ArrayList<>();
        counts.forEach((reason, count) -> rows.add(new ReasonCount(reason, count)));
        rows.sort(Comparator.comparingInt(ReasonCount::games).reversed());
        return rows;
    }
}
