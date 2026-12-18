package app.deepmove.practice;

import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import app.deepmove.api.ApiException;
import app.deepmove.classification.ClassifierSettings;
import app.deepmove.engine.Eval;
import app.deepmove.engine.EngineException;
import app.deepmove.engine.EnginePool;
import app.deepmove.engine.UciEngine;
import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.move.Move;
import io.github.wolfraam.chessgame.notation.NotationType;

// Retry mistakes (docs/contracts/practice.md): lists the positions and judges a try.
@Service
public class PracticeService {

    static final int MAX_LIMIT = 100;
    // A quicker search than the game analysis: the player is waiting for the answer.
    static final int CHECK_DEPTH = 14;
    // The engines may all be analyzing games; one is usually free again within a position or two.
    static final Duration ENGINE_WAIT = Duration.ofSeconds(15);
    // bestLine shows at most this many moves (same as the game review).
    private static final int MAX_LINE_MOVES = 6;
    // e.g. "g1f3", or "e7e8q" for a promotion.
    private static final Pattern UCI = Pattern.compile("[a-h][1-8][a-h][1-8][qrbn]?");

    private final PracticeRepository practiceRepository;
    private final EnginePool enginePool;
    private final ClassifierSettings classifierSettings;

    public PracticeService(PracticeRepository practiceRepository, EnginePool enginePool,
            ClassifierSettings classifierSettings) {
        this.practiceRepository = practiceRepository;
        this.enginePool = enginePool;
        this.classifierSettings = classifierSettings;
    }

    public List<PracticePosition> findPositions(int limit) {
        int clamped = Math.max(1, Math.min(limit, MAX_LIMIT));
        return practiceRepository.findPositions(clamped);
    }

    public PracticeCheckResponse check(PracticeCheckRequest request) {
        PracticeTarget target = practiceRepository.findTarget(request.gameId(), request.ply())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "practice_position_not_found",
                        "That move is not one of your analyzed mistakes or blunders."));

        ChessGame board = new ChessGame(target.fenBefore());
        Move move = parseLegalMove(board, request.uci());
        String yourSan = board.getNotation(NotationType.SAN, move);
        String tryUci = move.toUci();

        List<String> bestLine = bestLine(target.pvSan());
        String bestSan = bestLine.isEmpty() ? null : bestLine.get(0);

        PracticeJudge.Verdict verdict;
        if (tryUci.equals(target.bestUci())) {
            // The engine's own move: nothing to analyse.
            verdict = new PracticeJudge.Verdict(PracticeJudge.BEST, 0);
        } else {
            board.playMove(move);
            Eval evalAfter = evaluate(board);
            verdict = PracticeJudge.judge(target.winBefore(), evalAfter, target.playerIsWhite(),
                    classifierSettings.inaccuracy());
        }

        practiceRepository.saveAttempt(request.gameId(), request.ply(), tryUci, verdict.result());
        return new PracticeCheckResponse(verdict.result(), yourSan, bestSan, target.bestUci(), bestLine,
                verdict.winLoss());
    }

    // 400 unless `uci` is well formed and legal on `board`. Comparing with the legal moves (instead of
    // isLegalMove) also rejects a pawn reaching the last rank without a promotion letter.
    private static Move parseLegalMove(ChessGame board, String uci) {
        if (uci != null) {
            String normalized = uci.trim().toLowerCase();
            if (UCI.matcher(normalized).matches()) {
                Move move = Move.fromUci(normalized);
                if (board.getLegalMoves().contains(move)) {
                    return move;
                }
            }
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "illegal_move",
                "That move is not legal in this position.");
    }

    // The eval (White's point of view) of the position after the try.
    // Game-over positions need no engine, like in GameAnalyzer.
    private Eval evaluate(ChessGame boardAfter) {
        if (boardAfter.isCheckmate()) {
            return Eval.ofMate(0);
        }
        if (boardAfter.isStalemate()) {
            return Eval.ofCentipawns(0);
        }
        if (!enginePool.ensureAvailable()) {
            throw ApiException.engineUnavailable();
        }
        UciEngine engine = enginePool.borrow(ENGINE_WAIT);
        if (engine == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "engine_busy",
                    "The engine is busy analyzing games. Try again in a moment.");
        }
        try {
            return engine.analyse(boardAfter.getFen(), CHECK_DEPTH).eval();
        } catch (EngineException e) {
            // UciEngine restarts a crashed or stuck process itself, so the engine can go back to the pool
            // and the next check will most likely work.
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "engine_error",
                    "Stockfish stopped while checking your move. Please try again.");
        } finally {
            enginePool.release(engine);
        }
    }

    // pv_san is "Nf3 Nc6 O-O": the first move is the best move itself.
    private static List<String> bestLine(String pvSan) {
        if (pvSan == null || pvSan.isBlank()) {
            return List.of();
        }
        return List.of(pvSan.trim().split(" ")).stream().limit(MAX_LINE_MOVES).toList();
    }
}
