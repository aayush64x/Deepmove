package app.deepmove.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import app.deepmove.classification.Reclassifier;
import app.deepmove.engine.Eval;
import app.deepmove.engine.PositionAnalysis;
import app.deepmove.engine.UciEngine;
import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.move.Move;
import io.github.wolfraam.chessgame.notation.NotationType;

// Analyses one game: an eval for every position, then a label for every move.
@Component
public class GameAnalyzer {

    // bestLine in the API shows at most this many moves.
    static final int MAX_LINE_MOVES = 6;

    private final AnalysisRepository analysisRepository;
    private final Reclassifier reclassifier;

    public GameAnalyzer(AnalysisRepository analysisRepository, Reclassifier reclassifier) {
        this.analysisRepository = analysisRepository;
        this.reclassifier = reclassifier;
    }

    // `progress` is told the number of plies whose resulting position has an eval.
    // Throws (EngineException or other) when the analysis cannot finish; the job is then retried.
    public void analyze(long gameId, long configId, UciEngine engine, ProgressListener progress) {
        GameToAnalyze game = analysisRepository.loadGame(gameId);

        // Positions stored by an earlier attempt are not analysed again: a crashed job resumes.
        Set<Integer> alreadyEvaluated = analysisRepository.findEvaluatedPlies(gameId, configId);
        if (alreadyEvaluated.size() < game.positionCount()) {
            engine.newGame();
        }

        for (int ply = 0; ply < game.positionCount(); ply++) {
            if (!alreadyEvaluated.contains(ply)) {
                NewPositionEval positionEval = evaluatePosition(ply, game.fenOfPosition(ply), engine);
                analysisRepository.savePositionEval(gameId, configId, positionEval);
            }
            // Position k is the position after ply k, so k plies are done.
            progress.update(ply, game.moves().size());
        }

        reclassifier.classifyAndFinish(game, configId);
    }

    private NewPositionEval evaluatePosition(int ply, String fen, UciEngine engine) {
        ChessGame board = new ChessGame(fen);
        // Game-over positions need no engine (and Stockfish has no best move to give for them).
        if (board.isCheckmate()) {
            return new NewPositionEval(ply, Eval.ofMate(0), 0, null, List.of(), List.of());
        }
        if (board.isStalemate()) {
            return new NewPositionEval(ply, Eval.ofCentipawns(0), 0, null, List.of(), List.of());
        }

        PositionAnalysis analysis = engine.analyse(fen);
        List<String> pvSan = toSan(fen, analysis.pvUci(), MAX_LINE_MOVES);
        return new NewPositionEval(ply, analysis.eval(), analysis.depthReached(),
                analysis.bestUci(), analysis.pvUci(), pvSan);
    }

    // Plays the first `maxMoves` UCI moves from `fen` and returns them in SAN ("g1f3" -> "Nf3").
    // Stops early at a move the board does not accept, so a bad engine line never fails the job.
    static List<String> toSan(String fen, List<String> uciMoves, int maxMoves) {
        ChessGame board = new ChessGame(fen);
        List<String> sanMoves = new ArrayList<>();
        for (String uci : uciMoves) {
            if (sanMoves.size() >= maxMoves) {
                break;
            }
            Move move;
            try {
                move = Move.fromUci(uci);
            } catch (RuntimeException e) {
                break;
            }
            if (!board.isLegalMove(move)) {
                break;
            }
            sanMoves.add(board.getNotation(NotationType.SAN, move));
            board.playMove(move);
        }
        return sanMoves;
    }
}
