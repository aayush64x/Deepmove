package app.deepmove.insights;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.classification.ClassifierSettings;
import app.deepmove.player.PlayerRepository;

// The rows behind GET /api/insights. Like SummaryRepository, the analysis numbers come from a game's
// current analysis only (its analysis config and the current classifier version) and the player's
// own moves only, for the current player's games (docs/contracts/players.md).
@Repository
public class InsightsRepository {

    private final JdbcTemplate jdbcTemplate;
    private final PlayerRepository playerRepository;
    private final int classifierVersion;

    public InsightsRepository(JdbcTemplate jdbcTemplate, ClassifierSettings classifierSettings,
            PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.playerRepository = playerRepository;
        this.classifierVersion = classifierSettings.version();
    }

    // Every imported game, with its analysis totals when it has a current analysis.
    List<InsightsGame> findGames() {
        return jdbcTemplate.query("""
                SELECT g.player_color, g.player_result, g.result_reason, g.opening_family, g.played_at,
                       stats.game_id IS NOT NULL AS analyzed,
                       coalesce(stats.player_moves, 0) AS player_moves,
                       coalesce(stats.total_win_loss, 0) AS total_win_loss,
                       coalesce(stats.blunders, 0) AS blunders
                FROM games g
                LEFT JOIN (
                    SELECT ma.game_id,
                           count(*) AS player_moves,
                           sum(ma.win_loss) AS total_win_loss,
                           count(*) FILTER (WHERE ma.label = 'blunder') AS blunders
                    FROM games g2
                    JOIN move_analyses ma
                         ON ma.game_id = g2.id AND ma.config_id = g2.analysis_config_id
                        AND ma.classifier_version = ?
                    JOIN moves m
                         ON m.game_id = ma.game_id AND m.ply = ma.ply AND m.color = g2.player_color
                    GROUP BY ma.game_id
                ) stats ON stats.game_id = g.id
                WHERE g.user_id = ?
                """,
                (resultSet, rowNumber) -> new InsightsGame(
                        resultSet.getString("player_color"),
                        resultSet.getString("player_result"),
                        resultSet.getString("result_reason"),
                        resultSet.getString("opening_family"),
                        resultSet.getObject("played_at", OffsetDateTime.class).toInstant(),
                        resultSet.getBoolean("analyzed"),
                        resultSet.getInt("player_moves"),
                        resultSet.getDouble("total_win_loss"),
                        resultSet.getInt("blunders")),
                classifierVersion, playerRepository.findUserId());
    }

    // Every analyzed move of the player, with the position it was played from.
    List<InsightsMove> findPlayerMoves() {
        return jdbcTemplate.query("""
                SELECT m.ply, m.fen_before, ma.win_loss, ma.label
                FROM games g
                JOIN move_analyses ma
                     ON ma.game_id = g.id AND ma.config_id = g.analysis_config_id AND ma.classifier_version = ?
                JOIN moves m
                     ON m.game_id = ma.game_id AND m.ply = ma.ply AND m.color = g.player_color
                WHERE g.user_id = ?
                """,
                (resultSet, rowNumber) -> new InsightsMove(
                        resultSet.getInt("ply"),
                        resultSet.getString("fen_before"),
                        resultSet.getDouble("win_loss"),
                        resultSet.getString("label")),
                classifierVersion, playerRepository.findUserId());
    }
}
