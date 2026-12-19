package app.deepmove.practice;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.classification.ClassifierSettings;
import app.deepmove.player.PlayerRepository;
import app.deepmove.weaknesses.MotifDetector;
import app.deepmove.weaknesses.PlyKey;

// Practice positions: the player's own moves labelled mistake or blunder in a game's current analysis
// (the game's analysis config and the current classifier version, as in SummaryRepository).
// The engine's best move belongs to the position before the move (ply - 1); a move without one is
// left out, because there is nothing to compare a try with.
@Repository
public class PracticeRepository {

    private static final String PRACTICE_MOVES = """
            FROM move_analyses ma
            JOIN games g
                 ON g.id = ma.game_id AND g.analysis_config_id = ma.config_id
            JOIN moves m
                 ON m.game_id = ma.game_id AND m.ply = ma.ply AND m.color = g.player_color
            JOIN position_evals before_eval
                 ON before_eval.game_id = ma.game_id AND before_eval.ply = ma.ply - 1
                AND before_eval.config_id = ma.config_id
            WHERE ma.classifier_version = ? AND ma.label IN ('mistake', 'blunder')
              AND before_eval.best_uci IS NOT NULL
            """;

    private final JdbcTemplate jdbcTemplate;
    private final PlayerRepository playerRepository;
    private final int classifierVersion;

    public PracticeRepository(JdbcTemplate jdbcTemplate, ClassifierSettings classifierSettings,
            PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.playerRepository = playerRepository;
        this.classifierVersion = classifierSettings.version();
    }

    // All of the current player's positions, most recently played games first; within a game, in ply order. `motif` (or null
    // for all) keeps only the moves with that tactical motif. The motifs and the review schedule are
    // added by the service, which also sorts by the schedule and cuts the list.
    List<PracticePosition> findPositions(String motif) {
        String motifFilter = motif == null ? "" : """
                  AND EXISTS (
                      SELECT 1 FROM move_motifs mm
                      WHERE mm.game_id = ma.game_id AND mm.ply = ma.ply AND mm.config_id = ma.config_id
                        AND mm.classifier_version = ma.classifier_version AND mm.detector_version = ?
                        AND mm.motif = ?)
                """;
        Long userId = playerRepository.findUserId();
        Object[] arguments = motif == null
                ? new Object[] {classifierVersion, userId}
                : new Object[] {classifierVersion, userId, MotifDetector.VERSION, motif};
        return jdbcTemplate.query("""
                SELECT g.id AS game_id, ma.ply, m.fen_before, g.player_color, m.san, ma.label, ma.win_loss,
                       before_eval.pv_san, g.played_at,
                       CASE WHEN g.player_color = 'white' THEN g.black_username ELSE g.white_username END
                           AS opponent_username
                """ + PRACTICE_MOVES + """
                  AND g.user_id = ?
                """ + motifFilter + """
                ORDER BY g.played_at DESC, g.id DESC, ma.ply
                """,
                (resultSet, rowNumber) -> new PracticePosition(
                        resultSet.getLong("game_id"),
                        resultSet.getInt("ply"),
                        resultSet.getString("fen_before"),
                        resultSet.getString("player_color"),
                        resultSet.getString("san"),
                        resultSet.getString("label"),
                        resultSet.getDouble("win_loss"),
                        firstMove(resultSet.getString("pv_san")),
                        resultSet.getObject("played_at", OffsetDateTime.class).toInstant(),
                        resultSet.getString("opponent_username"),
                        List.of(),
                        PracticeSchedule.NEW,
                        null),
                arguments);
    }

    // Empty when the game or ply does not exist or that move is not a practice position.
    Optional<PracticeTarget> findTarget(long gameId, int ply) {
        List<PracticeTarget> targets = jdbcTemplate.query("""
                SELECT m.fen_before, g.player_color, ma.win_before, before_eval.best_uci, before_eval.pv_san
                """ + PRACTICE_MOVES + """
                  AND ma.game_id = ? AND ma.ply = ?
                """,
                (resultSet, rowNumber) -> new PracticeTarget(
                        resultSet.getString("fen_before"),
                        resultSet.getString("player_color").equals("white"),
                        resultSet.getDouble("win_before"),
                        resultSet.getString("best_uci"),
                        resultSet.getString("pv_san")),
                classifierVersion, gameId, ply);
        return targets.stream().findFirst();
    }

    // Every stored try, oldest first, with the local day it was made on.
    Map<PlyKey, List<PracticeSchedule.Attempt>> findAttempts(ZoneId zone) {
        Map<PlyKey, List<PracticeSchedule.Attempt>> attempts = new HashMap<>();
        jdbcTemplate.query("""
                SELECT game_id, ply, result, (created_at AT TIME ZONE ?)::date AS day
                FROM practice_attempts
                ORDER BY created_at, id
                """,
                resultSet -> {
                    PlyKey key = new PlyKey(resultSet.getLong("game_id"), resultSet.getInt("ply"));
                    attempts.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new PracticeSchedule.Attempt(
                            resultSet.getObject("day", LocalDate.class), resultSet.getString("result")));
                },
                zone.getId());
        return attempts;
    }

    void saveAttempt(long gameId, int ply, String uci, String result) {
        jdbcTemplate.update("INSERT INTO practice_attempts (game_id, ply, uci, result) VALUES (?, ?, ?, ?)",
                gameId, ply, uci, result);
    }

    // "Nf3 Nc6 O-O" gives "Nf3". Null or blank gives null.
    static String firstMove(String pvSan) {
        if (pvSan == null || pvSan.isBlank()) {
            return null;
        }
        return pvSan.trim().split(" ")[0];
    }
}
