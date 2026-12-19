package app.deepmove.practice;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import app.deepmove.api.ApiException;
import app.deepmove.chess.LegalMove;
import app.deepmove.classification.ClassifierSettings;
import app.deepmove.engine.Eval;
import app.deepmove.engine.EngineException;
import app.deepmove.engine.EnginePool;
import app.deepmove.engine.UciEngine;
import app.deepmove.time.LocalDays;
import app.deepmove.weaknesses.MotifRepository;
import app.deepmove.weaknesses.Motifs;
import app.deepmove.weaknesses.MoveMotif;
import app.deepmove.weaknesses.PlyKey;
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
    private static final List<String> STATUS_ORDER =
            List.of(PracticeSchedule.DUE, PracticeSchedule.NEW, PracticeSchedule.LATER);

    private final PracticeRepository practiceRepository;
    private final EnginePool enginePool;
    private final ClassifierSettings classifierSettings;
    private final MotifRepository motifRepository;
    private final LocalDays localDays;

    public PracticeService(PracticeRepository practiceRepository, EnginePool enginePool,
            ClassifierSettings classifierSettings, MotifRepository motifRepository, LocalDays localDays) {
        this.practiceRepository = practiceRepository;
        this.enginePool = enginePool;
        this.classifierSettings = classifierSettings;
        this.motifRepository = motifRepository;
        this.localDays = localDays;
    }

    // A practice position with its full review schedule (the Today plan words its reasons from it).
    public record ScheduledPosition(PracticePosition position, PracticeSchedule.Review review) {
    }

    // Due positions first, then new ones, then the rest (docs/contracts/training.md).
    // `motif` is null for all positions, or one of the motif ids.
    public List<PracticePosition> findPositions(int limit, String motif) {
        if (motif != null && !Motifs.ALL.contains(motif)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "unknown_motif", "Unknown motif: " + motif);
        }
        int clamped = Math.max(1, Math.min(limit, MAX_LIMIT));
        List<PracticePosition> positions = scheduledPositions(motif).stream()
                .limit(clamped)
                .map(ScheduledPosition::position)
                .toList();
        Map<PlyKey, List<MoveMotif>> motifs = motifRepository.findMotifs(
                positions.stream().map(PracticePosition::gameId).distinct().toList());
        return positions.stream()
                .map(position -> position.withMotifs(
                        motifs.getOrDefault(new PlyKey(position.gameId(), position.ply()), List.of())))
                .toList();
    }

    // Every practice position in review order: status (due, new, later), then due date; the sort is
    // stable, so the same status and date keep the newest games first.
    public List<ScheduledPosition> scheduledPositions(String motif) {
        LocalDate today = localDays.today();
        Map<PlyKey, List<PracticeSchedule.Attempt>> attempts = practiceRepository.findAttempts(localDays.zone());
        List<ScheduledPosition> scheduled = new ArrayList<>();
        for (PracticePosition position : practiceRepository.findPositions(motif)) {
            PracticeSchedule.Review review = PracticeSchedule.review(
                    attempts.getOrDefault(new PlyKey(position.gameId(), position.ply()), List.of()), today);
            scheduled.add(new ScheduledPosition(position.withReview(review), review));
        }
        scheduled.sort(Comparator
                .comparingInt((ScheduledPosition item) -> STATUS_ORDER.indexOf(item.review().status()))
                .thenComparing(item -> item.review().dueOn(), Comparator.nullsFirst(Comparator.naturalOrder())));
        return scheduled;
    }

    public PracticeCheckResponse check(PracticeCheckRequest request) {
        PracticeTarget target = practiceRepository.findTarget(request.gameId(), request.ply())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "practice_position_not_found",
                        "That move is not one of your analyzed mistakes or blunders."));

        ChessGame board = new ChessGame(target.fenBefore());
        Move move = LegalMove.parse(board, request.uci());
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
