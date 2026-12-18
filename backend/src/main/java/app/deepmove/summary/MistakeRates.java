package app.deepmove.summary;

// Averages over a set of analyzed games, rounded to one decimal.
// When `games` is 0 every other field is null (there is nothing to average).
public record MistakeRates(
        int games,
        Double averageWinLossPerMove,
        Double blundersPerGame,
        Double mistakesPerGame,
        Double inaccuraciesPerGame) {
}
