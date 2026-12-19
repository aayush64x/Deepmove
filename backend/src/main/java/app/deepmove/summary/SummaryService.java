package app.deepmove.summary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import app.deepmove.time.LocalDays;

// Builds GET /api/summary (docs/contracts/slice-3.md).
@Service
public class SummaryService {

    // `last10` covers this many of the most recently played analyzed games.
    static final int RECENT_GAMES = 10;
    static final int BIGGEST_BLUNDERS_LIMIT = 10;
    // `progress` cuts the games into blocks of this many (docs/contracts/progress.md).
    static final int PROGRESS_BLOCK = 10;

    private final SummaryRepository summaryRepository;
    private final LocalDays localDays;

    public SummaryService(SummaryRepository summaryRepository, LocalDays localDays) {
        this.summaryRepository = summaryRepository;
        this.localDays = localDays;
    }

    public SummaryResponse getSummary() {
        List<AnalyzedGameStats> analyzedGames = summaryRepository.findAnalyzedGamesNewestFirst();
        List<AnalyzedGameStats> recentGames = analyzedGames.subList(0, Math.min(RECENT_GAMES, analyzedGames.size()));

        return new SummaryResponse(
                summaryRepository.findRecord(),
                analyzedGames.size(),
                computeRates(analyzedGames),
                computeRates(recentGames),
                summaryRepository.findBiggestBlunders(BIGGEST_BLUNDERS_LIMIT),
                mainTimeClassOnly(summaryRepository.findRatingHistory()),
                computeProgress(summaryRepository.findGamesOldestFirst(), analyzedGames,
                        summaryRepository.findCountedPracticeTries(localDays.zone())));
    }

    // Ratings of different time classes do not belong on one line, so the chart shows the time class
    // the player has the most games in (the newer one on a tie).
    static List<RatingPoint> mainTimeClassOnly(List<RatingPoint> points) {
        Map<String, Long> counts = points.stream()
                .collect(Collectors.groupingBy(point -> String.valueOf(point.timeClass()), Collectors.counting()));
        String mainTimeClass = null;
        long mostGames = 0;
        for (RatingPoint point : points) {
            long games = counts.get(String.valueOf(point.timeClass()));
            if (games >= mostGames) {
                mostGames = games;
                mainTimeClass = String.valueOf(point.timeClass());
            }
        }
        String wanted = mainTimeClass;
        return points.stream().filter(point -> String.valueOf(point.timeClass()).equals(wanted)).toList();
    }

    // Blocks of 10 games, oldest first. A block's practice tries are the ones made from its first
    // game up to the next block's first game (the last block: up to now).
    static List<ProgressBlock> computeProgress(List<PlayedGame> gamesOldestFirst, List<AnalyzedGameStats> analyzed,
            List<CountedTry> tries) {
        Map<Long, AnalyzedGameStats> statsById = analyzed.stream()
                .collect(Collectors.toMap(AnalyzedGameStats::gameId, Function.identity()));
        List<ProgressBlock> blocks = new ArrayList<>();
        for (int start = 0; start < gamesOldestFirst.size(); start += PROGRESS_BLOCK) {
            int end = Math.min(start + PROGRESS_BLOCK, gamesOldestFirst.size());
            List<PlayedGame> games = gamesOldestFirst.subList(start, end);
            Instant from = games.get(0).playedAt();
            Instant until = end < gamesOldestFirst.size() ? gamesOldestFirst.get(end).playedAt() : Instant.MAX;
            boolean firstBlock = start == 0;

            long wins = games.stream().filter(PlayedGame::won).count();
            List<AnalyzedGameStats> blockStats = games.stream()
                    .map(game -> statsById.get(game.gameId()))
                    .filter(Objects::nonNull)
                    .toList();
            MistakeRates rates = computeRates(blockStats);
            // The first block also takes any practice from before its first game.
            List<CountedTry> blockTries = tries.stream()
                    .filter(attempt -> attempt.triedAt().isBefore(until))
                    .filter(attempt -> firstBlock || !attempt.triedAt().isBefore(from))
                    .toList();
            long correct = blockTries.stream().filter(CountedTry::correct).count();

            blocks.add(new ProgressBlock(start + 1, end, from, games.get(games.size() - 1).playedAt(), games.size(),
                    roundToOneDecimal(100.0 * wins / games.size()), rates.games(), rates.blundersPerGame(),
                    rates.averageWinLossPerMove(), blockTries.size(),
                    blockTries.isEmpty() ? null : roundToOneDecimal(100.0 * correct / blockTries.size())));
        }
        return blocks;
    }

    // The win loss average is per move over all the games' moves together, so a long game weighs more
    // than a short one. The label counts are per game.
    static MistakeRates computeRates(List<AnalyzedGameStats> games) {
        if (games.isEmpty()) {
            return new MistakeRates(0, null, null, null, null);
        }

        int totalMoves = 0;
        double totalWinLoss = 0;
        int totalBlunders = 0;
        int totalMistakes = 0;
        int totalInaccuracies = 0;
        for (AnalyzedGameStats game : games) {
            totalMoves += game.playerMoves();
            totalWinLoss += game.totalWinLoss();
            totalBlunders += game.blunders();
            totalMistakes += game.mistakes();
            totalInaccuracies += game.inaccuracies();
        }

        int gameCount = games.size();
        return new MistakeRates(
                gameCount,
                roundToOneDecimal(totalWinLoss / totalMoves),
                roundToOneDecimal((double) totalBlunders / gameCount),
                roundToOneDecimal((double) totalMistakes / gameCount),
                roundToOneDecimal((double) totalInaccuracies / gameCount));
    }

    // BigDecimal so 1.25 becomes 1.3 (half up), as people round, not 1.2 from binary floating point.
    static double roundToOneDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
