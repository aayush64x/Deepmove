package app.deepmove.openings;

import java.util.List;

// GET /api/openings/tree (docs/contracts/openings.md).
public record OpeningTreeResponse(
        String color,
        List<String> moves,
        String fen,
        int games,
        boolean playerToMove,
        List<NextMove> nextMoves) {

    public record NextMove(
            String san, int games, int wins, int losses, int draws, Double winRate,
            int analyzedGames, Double averageWinLossPerMove, Double bestMoveRate) {
    }
}
