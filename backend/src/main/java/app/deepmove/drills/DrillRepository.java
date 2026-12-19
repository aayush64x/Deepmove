package app.deepmove.drills;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.player.PlayerRepository;

// The drill_sessions table (Flyway V8): the current player's sessions.
@Repository
public class DrillRepository {

    // How the player has done on one drill, over its finished sessions.
    record DrillRecord(String drillId, boolean anySuccess, int finishedSessions) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final PlayerRepository playerRepository;

    public DrillRepository(JdbcTemplate jdbcTemplate, PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.playerRepository = playerRepository;
    }

    // Keyed by drill id; drills without a finished session are missing.
    Map<String, DrillRecord> findRecords() {
        List<DrillRecord> records = jdbcTemplate.query("""
                SELECT drill_id, bool_or(result = 'success') AS any_success, count(*) AS finished
                FROM drill_sessions
                WHERE user_id = ? AND result IS NOT NULL
                GROUP BY drill_id
                """,
                (resultSet, rowNumber) -> new DrillRecord(
                        resultSet.getString("drill_id"),
                        resultSet.getBoolean("any_success"),
                        resultSet.getInt("finished")),
                playerRepository.findUserId());
        return records.stream().collect(Collectors.toMap(DrillRecord::drillId, Function.identity()));
    }

    long createSession(String drillId) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO drill_sessions (user_id, drill_id) VALUES (?, ?) RETURNING id",
                Long.class, playerRepository.requireUserId(), drillId);
    }

    Optional<DrillSession> findSession(long sessionId) {
        return jdbcTemplate.query("""
                SELECT id, drill_id, moves, goal_in_reach, slipped, result FROM drill_sessions WHERE id = ?
                """,
                (resultSet, rowNumber) -> new DrillSession(
                        resultSet.getLong("id"),
                        resultSet.getString("drill_id"),
                        splitMoves(resultSet.getString("moves")),
                        resultSet.getBoolean("goal_in_reach"),
                        resultSet.getBoolean("slipped"),
                        resultSet.getString("result")),
                sessionId).stream().findFirst();
    }

    // Saves the moves so far; `result` and `endReason` are null while the game goes on.
    void updateSession(long sessionId, List<String> moves, boolean goalInReach, boolean slipped,
            String result, String endReason) {
        jdbcTemplate.update("""
                UPDATE drill_sessions
                SET moves = ?, goal_in_reach = ?, slipped = ?, result = ?, end_reason = ?,
                    finished_at = CASE WHEN ?::text IS NULL THEN NULL ELSE now() END
                WHERE id = ?
                """,
                String.join(" ", moves), goalInReach, slipped, result, endReason, result, sessionId);
    }

    private static List<String> splitMoves(String moves) {
        if (moves.isBlank()) {
            return List.of();
        }
        return Arrays.asList(moves.trim().split(" "));
    }
}
