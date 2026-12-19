package app.deepmove.training;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.weaknesses.PlyKey;

// The training_plan_items table (Flyway V10), and the training days found in practice tries and
// drill sessions. Days are local dates in the zone the caller passes.
@Repository
public class TrainingRepository {

    // A stored plan item; `done` is filled in by the service.
    record StoredItem(long id, String kind, String title, String reason, Long gameId, Integer ply,
            String drillId, String theme, boolean markedDone) {
    }

    private final JdbcTemplate jdbcTemplate;

    public TrainingRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    List<StoredItem> findItems(LocalDate day) {
        return jdbcTemplate.query("""
                SELECT id, kind, title, reason, game_id, ply, drill_id, theme, done_at IS NOT NULL AS marked_done
                FROM training_plan_items
                WHERE day = ?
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
                day);
    }

    // Two first visits at the same moment would both try to store a plan: the second one is ignored.
    void insertItems(LocalDate day, List<PlannedItem> items) {
        for (int position = 0; position < items.size(); position++) {
            PlannedItem item = items.get(position);
            jdbcTemplate.update("""
                    INSERT INTO training_plan_items (day, position, kind, title, reason, game_id, ply, drill_id, theme)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (day, position) DO NOTHING
                    """,
                    day, position, item.kind(), item.title(), item.reason(), item.gameId(), item.ply(),
                    item.drillId(), item.theme());
        }
    }

    // False when there is no such item on that day. Marking twice keeps the first time.
    boolean markDone(long id, LocalDate day) {
        int found = jdbcTemplate.update("""
                UPDATE training_plan_items SET done_at = coalesce(done_at, now()) WHERE id = ? AND day = ?
                """, id, day);
        return found > 0;
    }

    // Practice positions tried on that day.
    Set<PlyKey> findPositionsTried(LocalDate day, ZoneId zone) {
        return new HashSet<>(jdbcTemplate.query("""
                SELECT DISTINCT game_id, ply FROM practice_attempts WHERE (created_at AT TIME ZONE ?)::date = ?
                """,
                (resultSet, rowNumber) -> new PlyKey(resultSet.getLong("game_id"), resultSet.getInt("ply")),
                zone.getId(), day));
    }

    // Drills with a session finished on that day.
    Set<String> findDrillsFinished(LocalDate day, ZoneId zone) {
        return new HashSet<>(jdbcTemplate.queryForList("""
                SELECT DISTINCT drill_id FROM drill_sessions
                WHERE finished_at IS NOT NULL AND (finished_at AT TIME ZONE ?)::date = ?
                """, String.class, zone.getId(), day));
    }

    // Every day with a practice try, a finished drill session or a plan item marked done.
    Set<LocalDate> findTrainingDays(ZoneId zone) {
        return new HashSet<>(jdbcTemplate.queryForList("""
                SELECT (created_at AT TIME ZONE ?)::date FROM practice_attempts
                UNION
                SELECT (finished_at AT TIME ZONE ?)::date FROM drill_sessions WHERE finished_at IS NOT NULL
                UNION
                SELECT (done_at AT TIME ZONE ?)::date FROM training_plan_items WHERE done_at IS NOT NULL
                """, LocalDate.class, zone.getId(), zone.getId(), zone.getId()));
    }
}
