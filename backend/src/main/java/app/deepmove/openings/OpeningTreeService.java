package app.deepmove.openings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;

import app.deepmove.openings.OpeningTreeResponse.NextMove;

// Builds GET /api/openings/tree (docs/contracts/openings.md). Loads the player's games with one
// color and walks them here: a personal game collection is small.
@Service
public class OpeningTreeService {

    static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private final OpeningTreeRepository repository;

    public OpeningTreeService(OpeningTreeRepository repository) {
        this.repository = repository;
    }

    // `color` is "white" or "black"; `moves` holds at most 20 SAN moves (the controller checks both).
    public OpeningTreeResponse tree(String color, List<String> moves) {
        List<OpeningGame> reached = repository.findGames(color).stream()
                .filter(game -> game.startsWith(moves))
                .toList();

        int ply = moves.size();   // the next move is ply + 1, at index `ply`
        boolean playerToMove = color.equals("white") == (ply % 2 == 0);

        return new OpeningTreeResponse(
                color,
                moves,
                fenAfter(moves, reached),
                reached.size(),
                playerToMove,
                nextMoves(reached, ply, color, playerToMove));
    }

    private static String fenAfter(List<String> moves, List<OpeningGame> reached) {
        if (moves.isEmpty()) {
            return START_FEN;
        }
        if (reached.isEmpty()) {
            return null;
        }
        return reached.get(0).plies().get(moves.size() - 1).fenAfter();
    }

    private static List<NextMove> nextMoves(List<OpeningGame> reached, int ply, String color, boolean playerToMove) {
        if (ply >= OpeningTreeRepository.MAX_PLIES) {
            return List.of();
        }

        // Games that went on, grouped by their next move (a TreeMap, so ties stay in SAN order).
        Map<String, List<OpeningGame>> gamesByMove = new TreeMap<>();
        for (OpeningGame game : reached) {
            if (game.plies().size() > ply) {
                gamesByMove.computeIfAbsent(game.plies().get(ply).san(), key -> new ArrayList<>()).add(game);
            }
        }

        List<NextMove> rows = new ArrayList<>();
        gamesByMove.forEach((san, games) -> rows.add(nextMove(san, games, ply, color, playerToMove)));
        // Stable sort: equal counts keep the SAN order.
        rows.sort(Comparator.comparingInt(NextMove::games).reversed());
        return rows;
    }

    private static NextMove nextMove(String san, List<OpeningGame> games, int ply, String color, boolean playerToMove) {
        int wins = 0;
        int losses = 0;
        int draws = 0;
        int analyzedGames = 0;
        int playerMoves = 0;
        double totalWinLoss = 0;
        int bestMoves = 0;

        for (OpeningGame game : games) {
            switch (game.result()) {
                case "win" -> wins++;
                case "loss" -> losses++;
                default -> draws++;
            }
            if (!game.analyzed()) {
                continue;
            }
            analyzedGames++;
            // The whole opening of the game (moves 1-10), not only this position.
            for (OpeningPly openingPly : game.plies()) {
                if (openingPly.color().equals(color) && openingPly.winLoss() != null) {
                    playerMoves++;
                    totalWinLoss += openingPly.winLoss();
                }
            }
            OpeningPly next = game.plies().get(ply);
            if (next.uci().equals(next.bestUciBefore())) {
                bestMoves++;
            }
        }

        Double winRate = round(100.0 * wins / games.size());
        Double averageWinLoss = playerMoves == 0 ? null : round(totalWinLoss / playerMoves);
        Double bestMoveRate = !playerToMove || analyzedGames == 0 ? null : round(100.0 * bestMoves / analyzedGames);
        return new NextMove(san, games.size(), wins, losses, draws, winRate, analyzedGames, averageWinLoss, bestMoveRate);
    }

    // Half up, as people round (1.25 becomes 1.3), like the Insights numbers.
    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
