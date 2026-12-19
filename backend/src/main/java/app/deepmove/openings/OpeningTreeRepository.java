package app.deepmove.openings;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.classification.ClassifierSettings;
import app.deepmove.player.PlayerRepository;

// The games behind GET /api/openings/tree. Only the current player's games count.
@Repository
public class OpeningTreeRepository {

    // The tree covers moves 1-10.
    static final int MAX_PLIES = 20;

    private final JdbcTemplate jdbcTemplate;
    private final PlayerRepository playerRepository;
    private final int classifierVersion;

    public OpeningTreeRepository(JdbcTemplate jdbcTemplate, ClassifierSettings classifierSettings,
            PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.playerRepository = playerRepository;
        this.classifierVersion = classifierSettings.version();
    }

    // Every game the player played with `color`, with its first 20 plies and their current analysis.
    List<OpeningGame> findGames(String color) {
        Map<Long, String> resultByGame = new LinkedHashMap<>();
        Map<Long, List<OpeningPly>> pliesByGame = new LinkedHashMap<>();

        // LEFT JOIN moves: a game without moves still reached the start position.
        jdbcTemplate.query("""
                SELECT g.id, g.player_result, m.ply, m.color, m.san, m.uci, m.fen_after,
                       ma.win_loss, before_eval.best_uci
                FROM games g
                LEFT JOIN moves m ON m.game_id = g.id AND m.ply <= ?
                LEFT JOIN move_analyses ma
                       ON ma.game_id = m.game_id AND ma.ply = m.ply
                      AND ma.config_id = g.analysis_config_id AND ma.classifier_version = ?
                LEFT JOIN position_evals before_eval
                       ON before_eval.game_id = m.game_id AND before_eval.ply = m.ply - 1
                      AND before_eval.config_id = g.analysis_config_id
                WHERE g.user_id = ? AND g.player_color = ?
                ORDER BY g.id, m.ply
                """,
                resultSet -> {
                    long gameId = resultSet.getLong("id");
                    resultByGame.put(gameId, resultSet.getString("player_result"));
                    List<OpeningPly> plies = pliesByGame.computeIfAbsent(gameId, key -> new ArrayList<>());
                    if (resultSet.getObject("ply") != null) {
                        plies.add(new OpeningPly(
                                resultSet.getString("color"),
                                resultSet.getString("san"),
                                resultSet.getString("uci"),
                                resultSet.getString("fen_after"),
                                winLoss(resultSet),
                                resultSet.getString("best_uci")));
                    }
                },
                MAX_PLIES, classifierVersion, playerRepository.findUserId(), color);

        List<OpeningGame> games = new ArrayList<>();
        resultByGame.forEach((gameId, result) -> games.add(new OpeningGame(result, pliesByGame.get(gameId))));
        return games;
    }

    // win_loss is numeric(4, 1); null when the ply has no current analysis.
    private static Double winLoss(ResultSet resultSet) throws SQLException {
        BigDecimal winLoss = resultSet.getBigDecimal("win_loss");
        return winLoss == null ? null : winLoss.doubleValue();
    }
}
