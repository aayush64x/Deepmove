package app.deepmove.importer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

// Reads and writes `sync_state`: one row per player and monthly archive URL.
@Repository
public class SyncStateRepository {

    private final JdbcTemplate jdbcTemplate;

    public SyncStateRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Every archive we have fetched for this player, by archive URL.
    public Map<String, SyncState> findByArchiveUrl(long userId) {
        List<SyncState> rows = jdbcTemplate.query(
                "SELECT archive_url, etag, last_modified FROM sync_state WHERE user_id = ?",
                (resultSet, rowNumber) -> new SyncState(
                        resultSet.getString("archive_url"),
                        resultSet.getString("etag"),
                        resultSet.getString("last_modified")),
                userId);

        Map<String, SyncState> statesByUrl = new HashMap<>();
        for (SyncState row : rows) {
            statesByUrl.put(row.archiveUrl(), row);
        }
        return statesByUrl;
    }

    // Stores the headers of a fetch that returned the month's games (not a 304).
    public void saveFetched(long userId, String archiveUrl, String etag, String lastModified) {
        jdbcTemplate.update("""
                INSERT INTO sync_state (user_id, archive_url, etag, last_modified, last_fetched_at)
                VALUES (?, ?, ?, ?, now())
                ON CONFLICT (user_id, archive_url) DO UPDATE SET
                    etag = EXCLUDED.etag,
                    last_modified = EXCLUDED.last_modified,
                    last_fetched_at = EXCLUDED.last_fetched_at
                """,
                userId, archiveUrl, etag, lastModified);
    }

    // After a 304 the stored headers are still right; only the time of the check changes.
    public void markChecked(long userId, String archiveUrl) {
        jdbcTemplate.update(
                "UPDATE sync_state SET last_fetched_at = now() WHERE user_id = ? AND archive_url = ?",
                userId, archiveUrl);
    }
}
