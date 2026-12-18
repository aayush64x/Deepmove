package app.deepmove.summary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Service;

// Builds GET /api/summary (docs/contracts/slice-3.md).
@Service
public class SummaryService {

    // `last10` covers this many of the most recently played analyzed games.
    static final int RECENT_GAMES = 10;
    static final int BIGGEST_BLUNDERS_LIMIT = 10;

    private final SummaryRepository summaryRepository;

    public SummaryService(SummaryRepository summaryRepository) {
        this.summaryRepository = summaryRepository;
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
                summaryRepository.findRatingHistory());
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
