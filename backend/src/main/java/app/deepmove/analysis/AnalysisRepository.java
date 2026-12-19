package app.deepmove.analysis;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import app.deepmove.classification.ClassifierPly;
import app.deepmove.classification.MoveClassification;
import app.deepmove.engine.Eval;
import app.deepmove.player.PlayerRepository;

// Reads and writes `position_evals` and `move_analyses` (ply numbering: see V4__analysis.sql).
@Repository
public class AnalysisRepository {

    private final JdbcTemplate jdbcTemplate;
    private final PlayerRepository playerRepository;

    public AnalysisRepository(JdbcTemplate jdbcTemplate, PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.playerRepository = playerRepository;
    }

    public GameToAnalyze loadGame(long gameId) {
        String initialFen = jdbcTemplate.queryForObject(
                "SELECT initial_fen FROM games WHERE id = ?", String.class, gameId);
        List<MoveToAnalyze> moves = jdbcTemplate.query(
                "SELECT ply, color, uci, fen_after FROM moves WHERE game_id = ? ORDER BY ply",
                (resultSet, rowNumber) -> new MoveToAnalyze(
                        resultSet.getInt("ply"),
                        resultSet.getString("color"),
                        resultSet.getString("uci"),
                        resultSet.getString("fen_after")),
                gameId);
        return new GameToAnalyze(gameId, initialFen, moves);
    }

    // Positions of this game that already have an eval for this config (from an earlier, cut-off attempt).
    public Set<Integer> findEvaluatedPlies(long gameId, long configId) {
        List<Integer> plies = jdbcTemplate.queryForList(
                "SELECT ply FROM position_evals WHERE game_id = ? AND config_id = ?",
                Integer.class, gameId, configId);
        return new HashSet<>(plies);
    }

    // Written one position at a time, so a crash loses at most the position being analysed.
    public void savePositionEval(long gameId, long configId, NewPositionEval positionEval) {
        jdbcTemplate.update("""
                INSERT INTO position_evals (game_id, ply, config_id, cp, mate, depth_reached, best_uci, pv, pv_san)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (game_id, ply, config_id) DO UPDATE SET
                    cp = EXCLUDED.cp,
                    mate = EXCLUDED.mate,
                    depth_reached = EXCLUDED.depth_reached,
                    best_uci = EXCLUDED.best_uci,
                    pv = EXCLUDED.pv,
                    pv_san = EXCLUDED.pv_san
                """,
                gameId, positionEval.ply(), configId,
                positionEval.eval().cp(), positionEval.eval().mate(), positionEval.depthReached(),
                positionEval.bestUci(),
                String.join(" ", positionEval.pvUci()),
                String.join(" ", positionEval.pvSan()));
    }

    // In ply order.
    public List<StoredPositionEval> findPositionEvals(long gameId, long configId) {
        return jdbcTemplate.query(
                "SELECT ply, cp, mate, best_uci FROM position_evals WHERE game_id = ? AND config_id = ? ORDER BY ply",
                (resultSet, rowNumber) -> new StoredPositionEval(
                        resultSet.getInt("ply"),
                        new Eval(resultSet.getObject("cp", Integer.class), resultSet.getObject("mate", Integer.class)),
                        resultSet.getString("best_uci")),
                gameId, configId);
    }

    // Games whose analysis is shown in the UI, with the config of that analysis: [gameId, configId].
    public List<long[]> findAnalyzedGames() {
        return jdbcTemplate.query(
                "SELECT id, analysis_config_id FROM games WHERE analysis_config_id IS NOT NULL ORDER BY id",
                (resultSet, rowNumber) -> new long[] {
                        resultSet.getLong("id"), resultSet.getLong("analysis_config_id") });
    }

    // Replaces the labels of one game for this config and classifier version, all or nothing.
    @Transactional
    public void saveMoveAnalyses(long gameId, long configId, int classifierVersion,
                                 List<ClassifierPly> plies, List<MoveClassification> classifications) {
        jdbcTemplate.update(
                "DELETE FROM move_analyses WHERE game_id = ? AND config_id = ? AND classifier_version = ?",
                gameId, configId, classifierVersion);

        List<Object[]> rows = new ArrayList<>();
        for (int index = 0; index < plies.size(); index++) {
            ClassifierPly ply = plies.get(index);
            MoveClassification classification = classifications.get(index);
            rows.add(new Object[] {
                    gameId, ply.ply(), configId, classifierVersion,
                    ply.evalBefore().cp(), ply.evalBefore().mate(),
                    ply.evalAfter().cp(), ply.evalAfter().mate(),
                    classification.winBefore(), classification.winAfter(), classification.winLoss(),
                    classification.label(),
                    // Sent as "missed_mate,missed_win" and split by Postgres; "" becomes an empty array.
                    String.join(",", classification.flags())
            });
        }
        jdbcTemplate.batchUpdate("""
                INSERT INTO move_analyses (
                    game_id, ply, config_id, classifier_version,
                    eval_before_cp, eval_before_mate, eval_after_cp, eval_after_mate,
                    win_before, win_after, win_loss, label, flags)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, string_to_array(?, ','))
                """, rows);
    }

    // The last step of an analysis: labels and the game's status change together, so the UI never
    // sees an "analyzed" game without labels.
    @Transactional
    public void saveMoveAnalysesAndMarkAnalyzed(long gameId, long configId, int classifierVersion,
                                                List<ClassifierPly> plies, List<MoveClassification> classifications) {
        saveMoveAnalyses(gameId, configId, classifierVersion, plies, classifications);
        jdbcTemplate.update(
                "UPDATE games SET analysis_status = 'analyzed', analysis_config_id = ? WHERE id = ?",
                configId, gameId);
    }

    public boolean gameExists(long gameId) {
        Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM games WHERE id = ?", Long.class, gameId);
        return count != null && count > 0;
    }

    public String findAnalysisStatus(long gameId) {
        return jdbcTemplate.queryForObject("SELECT analysis_status FROM games WHERE id = ?", String.class, gameId);
    }

    // True when the game's current analysis was made with this config.
    public boolean isAnalyzedWithConfig(long gameId, long configId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM games
                WHERE id = ? AND analysis_status = 'analyzed' AND analysis_config_id = ?
                """, Long.class, gameId, configId);
        return count != null && count > 0;
    }

    // The current player's games that still need an analysis.
    public List<Long> findGamesToQueue() {
        return jdbcTemplate.queryForList("""
                SELECT id FROM games
                WHERE user_id = ? AND analysis_status IN ('not_analyzed', 'failed')
                ORDER BY played_at DESC, id
                """, Long.class, playerRepository.findUserId());
    }

    public long countFailedGames() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM games WHERE user_id = ? AND analysis_status = 'failed'", Long.class,
                playerRepository.findUserId());
        return count == null ? 0 : count;
    }
}
