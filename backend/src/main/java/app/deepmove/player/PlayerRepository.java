package app.deepmove.player;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

// The app has a single player, so this repository always works on the first row of `users`.
@Repository
public class PlayerRepository {

    private final JdbcTemplate jdbcTemplate;

    public PlayerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PlayerProfile findProfile() {
        List<PlayerProfile> rows = jdbcTemplate.query(
                "SELECT chesscom_username, last_synced_at FROM users ORDER BY id LIMIT 1",
                (resultSet, rowNumber) -> new PlayerProfile(
                        resultSet.getString("chesscom_username"),
                        resultSet.getObject("last_synced_at", OffsetDateTime.class)));

        if (rows.isEmpty()) {
            return new PlayerProfile(null, null);
        }
        return rows.get(0);
    }

    public void saveUsername(String chesscomUsername) {
        int updatedRows = jdbcTemplate.update(
                "UPDATE users SET chesscom_username = ? WHERE id = (SELECT min(id) FROM users)",
                chesscomUsername);

        if (updatedRows == 0) {
            jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES (?)", chesscomUsername);
        }
    }

    // Returns null when no player has been saved yet.
    public Long findUserId() {
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM users ORDER BY id LIMIT 1", Long.class);
        if (ids.isEmpty()) {
            return null;
        }
        return ids.get(0);
    }

    public void markSynced(long userId) {
        jdbcTemplate.update("UPDATE users SET last_synced_at = now() WHERE id = ?", userId);
    }
}
