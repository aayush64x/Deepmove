package app.deepmove.training;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.player.PlayerRepository;
import app.deepmove.weaknesses.PlyKey;

// The training_plan_items table (Flyway V10), and the training days found in practice tries and
// drill sessions, all for the current player. Days are local dates in the zone the caller passes.
@Repository
public class TrainingRepository {

    // A stored plan item; `done` is filled in by the service.
    record StoredItem(long id, String kind, String title, String reason, Long gameId, Integer ply,
            String drillId, String theme, boolean markedDone) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final PlayerRepository playerRepository;

    public TrainingRepository(JdbcTemplate jdbcTemplate, PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.playerRepository = playerRepository;
    }

    List<StoredItem> findItems(LocalDate day) {
        return jdbcTemplate.query("""
                SELECT id, kind, title, reason, game_id, ply, drill_id, theme, done_at IS NOT NULL AS marked_done
                FROM training_plan_items
                WHERE user_id = ? AND day = ?
                ORDER BY position
                """,
                (resultSet, rowNumber) -> new StoredItem(
                        resultSet.getLong("id"),
                        resultSet.getString("kind"),
                        resultSet.getString("title"),
                        resultSet.getString("reason"),
                        resultSet.getObject("game_id", Long.class),
                        resultSet.getObject("ply", Integer.class),
                        resultSet.getString("drill_id"),
                        resultSet.getString("theme"),
                        resultSet.getBoolean("marked_done")),
                playerRepository.findUserId(), day);
    }

    // Two first visits at the same moment would both try to store a plan: the second one is ignored.
    void insertItems(LocalDate day, List<PlannedItem> items) {
        long userId = playerRepository.requireUserId();
        for (int position = 0; position < items.size(); position++) {
            PlannedItem item = items.get(position);
            jdbcTemplate.update("""
                    INSERT INTO training_plan_items
                        (user_id, day, position, kind, title, reason, game_id, ply, drill_id, theme)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (user_id, day, position) DO NOTHING
                    """,
                    userId, day, position, item.kind(), item.title(), item.reason(), item.gameId(), item.ply(),
                    item.drillId(), item.theme());
        }
    }

    // False when there is no such item on that day. Marking twice keeps the first time.
    boolean markDone(long id, LocalDate day) {
        int found = jdbcTemplate.update("""
                UPDATE training_plan_items SET done_at = coalesce(done_at, now())
                WHERE id = ? AND day = ? AND user_id = ?
                """, id, day, playerRepository.findUserId());
        return found > 0;
    }

    // The current player's rating in their most recent game, or null when no game has one.
    Integer findLatestRating() {
        List<Integer> ratings = jdbcTemplate.queryForList("""
                SELECT CASE WHEN player_color = 'white' THEN white_rating ELSE black_rating END AS rating
                FROM games
                WHERE user_id = ?
                ORDER BY played_at DESC, id DESC
                LIMIT 1
                """, Integer.class, playerRepository.findUserId());
        return ratings.isEmpty() ? null : ratings.get(0);
    }

    // Practice positions tried on that day.
    Set<PlyKey> findPositionsTried(LocalDate day, ZoneId zone) {
        return new HashSet<>(jdbcTemplate.query("""
                SELECT DISTINCT pa.game_id, pa.ply
                FROM practice_attempts pa
                JOIN games g ON g.id = pa.game_id
                WHERE g.user_id = ? AND (pa.created_at AT TIME ZONE ?)::date = ?
                """,
                (resultSet, rowNumber) -> new PlyKey(resultSet.getLong("game_id"), resultSet.getInt("ply")),
                playerRepository.findUserId(), zone.getId(), day));
    }

    // Drills with a session finished on that day.
    Set<String> findDrillsFinished(LocalDate day, ZoneId zone) {
        return new HashSet<>(jdbcTemplate.queryForList("""
                SELECT DISTINCT drill_id FROM drill_sessions
                WHERE user_id = ? AND finished_at IS NOT NULL AND (finished_at AT TIME ZONE ?)::date = ?
                """, String.class, playerRepository.findUserId(), zone.getId(), day));
    }

    // Every day with a practice try, a finished drill session or a plan item marked done.
    Set<LocalDate> findTrainingDays(ZoneId zone) {
        Long userId = playerRepository.findUserId();
        return new HashSet<>(jdbcTemplate.queryForList("""
                SELECT (pa.created_at AT TIME ZONE ?)::date
                FROM practice_attempts pa JOIN games g ON g.id = pa.game_id WHERE g.user_id = ?
                UNION
                SELECT (finished_at AT TIME ZONE ?)::date FROM drill_sessions
                WHERE user_id = ? AND finished_at IS NOT NULL
                UNION
                SELECT (done_at AT TIME ZONE ?)::date FROM training_plan_items
                WHERE user_id = ? AND done_at IS NOT NULL
                """, LocalDate.class, zone.getId(), userId, zone.getId(), userId, zone.getId(), userId));
    }
}
