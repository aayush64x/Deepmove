package app.deepmove.practice;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.jdbc.core.JdbcTemplate;

import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.move.IllegalMoveException;
import io.github.wolfraam.chessgame.notation.NotationType;

// Writes games, moves and analysis straight into the tables for the practice tests.
// Moves are given in SAN; the real FENs and UCI moves are worked out with the chess library,
// because the check endpoint replays the try on the stored position.
public class PracticeFixtures {

    public static final int CURRENT_CLASSIFIER_VERSION = 1;   // deepmove.classifier.version in application.yml
    private static final Instant DAY_ONE = Instant.parse("2026-11-01T19:00:00Z");

    private final JdbcTemplate jdbcTemplate;
    private final long userId;
    private final long configId;

    public PracticeFixtures(JdbcTemplate jdbcTemplate, long userId, long configId) {
        this.jdbcTemplate = jdbcTemplate;
        this.userId = userId;
        this.configId = configId;
    }

    // Game n is played on day n with the player as White, against "opponent" + n.
    // `analyzed` sets the game's analysis config, like a finished analysis does.
    public long insertGame(int n, boolean analyzed, String... sans) {
        long gameId = jdbcTemplate.queryForObject("""
                INSERT INTO games (user_id, source, source_game_id, pgn, player_color, white_username,
                                   black_username, player_result, played_at, ply_count, initial_fen)
                VALUES (?, 'chesscom', ?, '', 'white', 'DeepmoveTester', ?, 'loss', ?, ?, ?)
                RETURNING id
                """, Long.class,
                userId, "practice-" + n, "opponent" + n,
                Timestamp.from(DAY_ONE.plus(n - 1, ChronoUnit.DAYS)), sans.length, ChessGame.STANDARD_INITIAL_FEN);
        if (analyzed) {
            jdbcTemplate.update("UPDATE games SET analysis_config_id = ?, analysis_status = 'analyzed' WHERE id = ?",
                    configId, gameId);
        }

        ChessGame board = new ChessGame();
        for (int ply = 1; ply <= sans.length; ply++) {
            String fenBefore = board.getFen();
            try {
                board.playMove(NotationType.SAN, sans[ply - 1]);
            } catch (IllegalMoveException e) {
                throw new IllegalArgumentException("Bad test move " + sans[ply - 1], e);
            }
            jdbcTemplate.update("""
                    INSERT INTO moves (game_id, ply, color, san, uci, fen_before, fen_after)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, gameId, ply, ply % 2 == 1 ? "white" : "black", sans[ply - 1],
                    board.getLastMove().toUci(), fenBefore, board.getFen());
        }
        return gameId;
    }

    public void insertMoveAnalysis(long gameId, int ply, int classifierVersion, double winBefore, double winLoss,
            String label) {
        jdbcTemplate.update("""
                INSERT INTO move_analyses (game_id, ply, config_id, classifier_version,
                                           win_before, win_after, win_loss, label)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, gameId, ply, configId, classifierVersion, winBefore, winBefore - winLoss, winLoss, label);
    }

    // The engine's verdict on position `ply` (the position after ply moves).
    public void insertPositionEval(long gameId, int ply, String bestUci, String pvSan) {
        jdbcTemplate.update("""
                INSERT INTO position_evals (game_id, ply, config_id, cp, depth_reached, best_uci, pv_san)
                VALUES (?, ?, ?, 20, 18, ?, ?)
                """, gameId, ply, configId, bestUci, pvSan);
    }
}
