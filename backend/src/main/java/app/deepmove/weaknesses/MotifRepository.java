package app.deepmove.weaknesses;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import app.deepmove.classification.ClassifierSettings;
import app.deepmove.engine.Eval;
import app.deepmove.player.PlayerRepository;

// Reads and writes `move_motifs` and `motif_scans`. "Current" findings are those of a game's current
// analysis (its analysis config), the current classifier version and the current detector version.
@Repository
public class MotifRepository {

    private static final String CURRENT_FINDINGS = """
            FROM move_motifs mm
            JOIN games g ON g.id = mm.game_id AND g.analysis_config_id = mm.config_id
            WHERE mm.classifier_version = ? AND mm.detector_version = ?
            """;

    private final JdbcTemplate jdbcTemplate;
    private final PlayerRepository playerRepository;
    private final int classifierVersion;

    public MotifRepository(JdbcTemplate jdbcTemplate, ClassifierSettings classifierSettings,
            PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.playerRepository = playerRepository;
        this.classifierVersion = classifierSettings.version();
    }

    // [game id, analysis config id] of every analyzed game of every player; with `onlyUnscanned`, only those not yet
    // scanned with the current classifier and detector versions.
    List<long[]> findGamesToScan(boolean onlyUnscanned) {
        String unscanned = !onlyUnscanned ? "" : """
                  AND NOT EXISTS (
                      SELECT 1 FROM motif_scans s
                      WHERE s.game_id = g.id AND s.config_id = g.analysis_config_id
                        AND s.classifier_version = ? AND s.detector_version = ?)
                """;
        Object[] arguments = onlyUnscanned
                ? new Object[] {classifierVersion, MotifDetector.VERSION}
                : new Object[0];
        return jdbcTemplate.query(
                "SELECT g.id, g.analysis_config_id FROM games g WHERE g.analysis_config_id IS NOT NULL "
                        + unscanned + " ORDER BY g.id",
                (resultSet, rowNumber) -> new long[] {resultSet.getLong("id"), resultSet.getLong("analysis_config_id")},
                arguments);
    }

    // The player's mistakes and blunders in one game, with the engine lines before and after each.
    // Move k is played from position k-1 (the best line) and leads to position k (the reply line).
    List<MistakeToScan> findMistakes(long gameId, long configId) {
        return jdbcTemplate.query("""
                SELECT ma.ply, m.fen_before, m.uci, g.player_color, ma.flags,
                       before_eval.pv AS best_pv, before_eval.cp AS before_cp, before_eval.mate AS before_mate,
                       after_eval.pv AS reply_pv, after_eval.cp AS after_cp, after_eval.mate AS after_mate
                FROM move_analyses ma
                JOIN games g ON g.id = ma.game_id
                JOIN moves m ON m.game_id = ma.game_id AND m.ply = ma.ply AND m.color = g.player_color
                JOIN position_evals before_eval
                     ON before_eval.game_id = ma.game_id AND before_eval.ply = ma.ply - 1
                    AND before_eval.config_id = ma.config_id
                JOIN position_evals after_eval
                     ON after_eval.game_id = ma.game_id AND after_eval.ply = ma.ply
                    AND after_eval.config_id = ma.config_id
                WHERE ma.game_id = ? AND ma.config_id = ? AND ma.classifier_version = ?
                  AND ma.label IN ('mistake', 'blunder')
                ORDER BY ma.ply
                """,
                (resultSet, rowNumber) -> new MistakeToScan(
                        resultSet.getInt("ply"),
                        resultSet.getString("fen_before"),
                        resultSet.getString("uci"),
                        resultSet.getString("player_color").equals("white"),
                        uciMoves(resultSet.getString("best_pv")),
                        uciMoves(resultSet.getString("reply_pv")),
                        new Eval(resultSet.getObject("before_cp", Integer.class),
                                resultSet.getObject("before_mate", Integer.class)),
                        new Eval(resultSet.getObject("after_cp", Integer.class),
                                resultSet.getObject("after_mate", Integer.class)),
                        flags(resultSet)),
                gameId, configId, classifierVersion);
    }

    // Replaces one game's findings for the current versions and records the scan, all or nothing.
    @Transactional
    void replaceFindings(long gameId, long configId, List<MotifFinding> findings) {
        jdbcTemplate.update("""
                DELETE FROM move_motifs
                WHERE game_id = ? AND config_id = ? AND classifier_version = ? AND detector_version = ?
                """, gameId, configId, classifierVersion, MotifDetector.VERSION);
        List<Object[]> rows = new ArrayList<>();
        for (MotifFinding finding : findings) {
            rows.add(new Object[] {gameId, finding.ply(), configId, classifierVersion, MotifDetector.VERSION,
                    finding.motif(), finding.confidence(), finding.detail()});
        }
        jdbcTemplate.batchUpdate("""
                INSERT INTO move_motifs (game_id, ply, config_id, classifier_version, detector_version,
                                         motif, confidence, detail)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, rows);
        jdbcTemplate.update("""
                INSERT INTO motif_scans (game_id, config_id, classifier_version, detector_version)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (game_id, config_id, classifier_version, detector_version) DO UPDATE SET scanned_at = now()
                """, gameId, configId, classifierVersion, MotifDetector.VERSION);
    }

    // The current motifs of the given games, by move, in the contract's motif order.
    public Map<PlyKey, List<MoveMotif>> findMotifs(Collection<Long> gameIds) {
        if (gameIds.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(", ", Collections.nCopies(gameIds.size(), "?"));
        List<Object> arguments = new ArrayList<>(List.of(classifierVersion, MotifDetector.VERSION));
        arguments.addAll(gameIds);
        Map<PlyKey, List<MoveMotif>> motifs = new HashMap<>();
        jdbcTemplate.query(
                "SELECT mm.game_id, mm.ply, mm.motif, mm.confidence, mm.detail " + CURRENT_FINDINGS
                        + " AND mm.game_id IN (" + placeholders + ")",
                (ResultSet resultSet) -> {
                    PlyKey key = new PlyKey(resultSet.getLong("game_id"), resultSet.getInt("ply"));
                    motifs.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new MoveMotif(
                            resultSet.getString("motif"), resultSet.getString("confidence"), resultSet.getString("detail")));
                },
                arguments.toArray());
        motifs.values().forEach(list -> list.sort((a, b) -> Motifs.ALL.indexOf(a.motif()) - Motifs.ALL.indexOf(b.motif())));
        return motifs;
    }

    // The current player's analyzed games.
    long countAnalyzedGames() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM games WHERE user_id = ? AND analysis_config_id IS NOT NULL", Long.class,
                playerRepository.findUserId());
        return count == null ? 0 : count;
    }

    // The current player's analyzed games scanned with the current versions, most recently played first.
    List<ScannedGame> findScannedGames() {
        return jdbcTemplate.query("""
                SELECT g.id, g.played_at
                FROM games g
                JOIN motif_scans s
                     ON s.game_id = g.id AND s.config_id = g.analysis_config_id
                    AND s.classifier_version = ? AND s.detector_version = ?
                WHERE g.user_id = ?
                ORDER BY g.played_at DESC, g.id DESC
                """,
                (resultSet, rowNumber) -> new ScannedGame(
                        resultSet.getLong("id"),
                        resultSet.getObject("played_at", OffsetDateTime.class).toInstant()),
                classifierVersion, MotifDetector.VERSION, playerRepository.findUserId());
    }

    // Every current finding in the current player's games, newest game first, then by ply.
    List<ProfileFinding> findProfileFindings() {
        return jdbcTemplate.query("""
                SELECT mm.game_id, mm.ply, mm.motif, mm.confidence, mm.detail, m.san, m.color,
                       ma.label, ma.win_loss, g.played_at,
                       CASE WHEN g.player_color = 'white' THEN g.black_username ELSE g.white_username END
                           AS opponent_username
                FROM move_motifs mm
                JOIN games g ON g.id = mm.game_id AND g.analysis_config_id = mm.config_id
                JOIN moves m ON m.game_id = mm.game_id AND m.ply = mm.ply
                JOIN move_analyses ma
                     ON ma.game_id = mm.game_id AND ma.ply = mm.ply AND ma.config_id = mm.config_id
                    AND ma.classifier_version = mm.classifier_version
                WHERE mm.classifier_version = ? AND mm.detector_version = ? AND g.user_id = ?
                ORDER BY g.played_at DESC, g.id DESC, mm.ply
                """,
                (resultSet, rowNumber) -> new ProfileFinding(
                        resultSet.getLong("game_id"),
                        resultSet.getInt("ply"),
                        resultSet.getString("motif"),
                        resultSet.getString("confidence"),
                        resultSet.getString("detail"),
                        resultSet.getString("san"),
                        resultSet.getString("color"),
                        resultSet.getString("label"),
                        resultSet.getDouble("win_loss"),
                        resultSet.getObject("played_at", OffsetDateTime.class).toInstant(),
                        resultSet.getString("opponent_username")),
                classifierVersion, MotifDetector.VERSION, playerRepository.findUserId());
    }

    // "e2e4 e7e5" -> [e2e4, e7e5]. Null or blank gives an empty list.
    private static List<String> uciMoves(String pv) {
        if (pv == null || pv.isBlank()) {
            return List.of();
        }
        return List.of(pv.trim().split(" "));
    }

    private static List<String> flags(ResultSet resultSet) throws SQLException {
        Array flags = resultSet.getArray("flags");
        return flags == null ? List.of() : List.of((String[]) flags.getArray());
    }
}
