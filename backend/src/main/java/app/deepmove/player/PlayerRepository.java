package app.deepmove.player;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.api.ApiException;

// The `users` table. Every Chess.com username is its own player; the current player is the one
// picked last on the setup page (newest `selected_at`). Every page shows only the current player's data.
@Repository
public class PlayerRepository {

    private static final String CURRENT_PLAYER = "ORDER BY selected_at DESC, id DESC LIMIT 1";

    private final JdbcTemplate jdbcTemplate;

    public PlayerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PlayerProfile findProfile() {
        List<PlayerProfile> rows = jdbcTemplate.query("""
                SELECT chesscom_username, last_synced_at, time_classes, rating_goal, time_zone
                FROM users
                """ + CURRENT_PLAYER,
                (resultSet, rowNumber) -> toProfile(resultSet));
        return rows.isEmpty() ? PlayerProfile.none() : rows.get(0);
    }

    // Adds the player, or updates the settings of a player saved before, and makes them current.
    // `timeClasses` are checked by PlayerService, so they are safe to put in an array literal.
    public void save(String chesscomUsername, List<String> timeClasses, Integer ratingGoal, String timeZone) {
        jdbcTemplate.update("""
                INSERT INTO users (chesscom_username, time_classes, rating_goal, time_zone, selected_at)
                VALUES (?, ?::text[], ?, ?, now())
                ON CONFLICT (chesscom_username) DO UPDATE SET
                    time_classes = EXCLUDED.time_classes,
                    rating_goal = EXCLUDED.rating_goal,
                    time_zone = EXCLUDED.time_zone,
                    selected_at = now()
                """,
                chesscomUsername, "{" + String.join(",", timeClasses) + "}", ratingGoal, timeZone);
    }

    // The current player's id, or null when no player has been saved yet.
    // Queries filter with `user_id = ?`, which matches no rows when this is null.
    public Long findUserId() {
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM users " + CURRENT_PLAYER, Long.class);
        return ids.isEmpty() ? null : ids.get(0);
    }

    // The current player's id, for writing rows that belong to them.
    public long requireUserId() {
        Long userId = findUserId();
        if (userId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "username_required", "Set your Chess.com username first.");
        }
        return userId;
    }

    public void markSynced(long userId) {
        jdbcTemplate.update("UPDATE users SET last_synced_at = now() WHERE id = ?", userId);
    }

    private static PlayerProfile toProfile(ResultSet resultSet) throws SQLException {
        String[] timeClasses = (String[]) resultSet.getArray("time_classes").getArray();
        return new PlayerProfile(
                resultSet.getString("chesscom_username"),
                resultSet.getObject("last_synced_at", OffsetDateTime.class),
                Arrays.asList(timeClasses),
                resultSet.getObject("rating_goal", Integer.class),
                resultSet.getString("time_zone"));
    }
}
