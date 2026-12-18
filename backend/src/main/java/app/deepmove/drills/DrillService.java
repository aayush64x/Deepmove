package app.deepmove.drills;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import app.deepmove.api.ApiException;
import app.deepmove.chess.LegalMove;
import app.deepmove.engine.EngineException;
import app.deepmove.engine.EnginePool;
import app.deepmove.engine.PositionAnalysis;
import app.deepmove.engine.UciEngine;
import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.move.Move;
import io.github.wolfraam.chessgame.notation.NotationType;

// Endgame and drill practice (docs/contracts/drills.md): the player plays a drill against Stockfish.
@Service
public class DrillService {

    // The engine's reply: deep enough to defend well, quick enough to answer in under a second.
    static final int REPLY_DEPTH = 22;
    static final int REPLY_TIME_MS = 800;
    // The engines may all be analyzing games; one is usually free again within a position or two.
    static final Duration ENGINE_WAIT = Duration.ofSeconds(15);

    private final DrillCatalog catalog;
    private final DrillRepository repository;
    private final EnginePool enginePool;

    public DrillService(DrillCatalog catalog, DrillRepository repository, EnginePool enginePool) {
        this.catalog = catalog;
        this.repository = repository;
        this.enginePool = enginePool;
    }

    public List<DrillListItem> list() {
        Map<String, DrillRepository.DrillRecord> records = repository.findRecords();
        return catalog.all().stream()
                .map(drill -> DrillListItem.of(drill, records.get(drill.id())))
                .toList();
    }

    public DrillSessionResponse start(String drillId) {
        Drill drill = findDrill(drillId);
        long sessionId = repository.createSession(drill.id());
        return new DrillSessionResponse(sessionId, drill.id(), drill.fen(), drill.playerColor(), drill.goal());
    }

    public DrillMoveResponse move(long sessionId, DrillMoveRequest request) {
        DrillSession session = repository.findSession(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "drill_session_not_found",
                        "Drill session " + sessionId + " does not exist."));
        if (session.isOver()) {
            throw new ApiException(HttpStatus.CONFLICT, "drill_session_over",
                    "This drill is over. Restart it to play again.");
        }
        Drill drill = findDrill(session.drillId());

        ChessGame game = replay(drill, session.moves());
        List<String> moves = new ArrayList<>(session.moves());
        DrillMoveResponse.PlayedMove yourMove = play(game, LegalMove.parse(game, request.uci()), moves);

        DrillRules.Outcome outcome = DrillRules.outcome(game, drill);
        if (outcome != null) {
            // The player's move ended the game: no reply, and no search to judge the goal by.
            save(session, moves, session.goalInReach(), false, outcome);
            return new DrillMoveResponse(yourMove, null, game.getFen(), outcome, false);
        }

        PositionAnalysis analysis = searchReply(game.getFen());
        boolean goalInReach = DrillRules.goalInReach(drill, analysis.eval());
        boolean goalSlipped = session.goalInReach() && !goalInReach;

        DrillMoveResponse.PlayedMove reply = play(game, Move.fromUci(analysis.bestUci()), moves);
        outcome = DrillRules.outcome(game, drill);
        save(session, moves, goalInReach, goalSlipped, outcome);
        return new DrillMoveResponse(yourMove, reply, game.getFen(), outcome, goalSlipped);
    }

    private Drill findDrill(String drillId) {
        return catalog.find(drillId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "drill_not_found",
                        "Drill " + drillId + " does not exist."));
    }

    // The session's position, with its history, so repetitions are seen.
    private static ChessGame replay(Drill drill, List<String> moves) {
        ChessGame game = new ChessGame(drill.fen());
        for (String uci : moves) {
            game.playMove(Move.fromUci(uci));
        }
        return game;
    }

    private static DrillMoveResponse.PlayedMove play(ChessGame game, Move move, List<String> moves) {
        String san = game.getNotation(NotationType.SAN, move);
        game.playMove(move);
        moves.add(move.toUci());
        return new DrillMoveResponse.PlayedMove(move.toUci(), san);
    }

    private void save(DrillSession session, List<String> moves, boolean goalInReach, boolean goalSlipped,
            DrillRules.Outcome outcome) {
        repository.updateSession(session.id(), moves, goalInReach, session.slipped() || goalSlipped,
                outcome == null ? null : outcome.result(),
                outcome == null ? null : outcome.reason());
    }

    // The engine's search of the position after the player's move: its best move is the reply.
    private PositionAnalysis searchReply(String fen) {
        if (!enginePool.ensureAvailable()) {
            throw ApiException.engineUnavailable();
        }
        UciEngine engine = enginePool.borrow(ENGINE_WAIT);
        if (engine == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "engine_busy",
                    "The engine is busy analyzing games. Try again in a moment.");
        }
        try {
            return engine.analyse(fen, REPLY_DEPTH, REPLY_TIME_MS);
        } catch (EngineException e) {
            // UciEngine restarts a crashed or stuck process itself, so the engine can go back to the pool.
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "engine_error",
                    "Stockfish stopped while answering your move. Please try again.");
        } finally {
            enginePool.release(engine);
        }
    }
}
