package app.deepmove.analysis;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.engine.EngineSettings;

// Reads and writes `analysis_configs`: one row per engine + settings combination.
@Repository
public class AnalysisConfigRepository {

    private final JdbcTemplate jdbcTemplate;

    public AnalysisConfigRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Returns the id of the config row for these settings, adding the row the first time.
    public long findOrCreate(String engineName, EngineSettings settings) {
        jdbcTemplate.update("""
                INSERT INTO analysis_configs (engine_name, depth, move_time_cap_ms, multipv, hash_mb)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (engine_name, depth, move_time_cap_ms, multipv, hash_mb) DO NOTHING
                """,
                engineName, settings.depth(), settings.moveTimeCapMs(), EngineSettings.MULTIPV, settings.hashMb());
        Long id = jdbcTemplate.queryForObject("""
                SELECT id FROM analysis_configs
                WHERE engine_name = ? AND depth = ? AND move_time_cap_ms = ? AND multipv = ? AND hash_mb = ?
                """,
                Long.class,
                engineName, settings.depth(), settings.moveTimeCapMs(), EngineSettings.MULTIPV, settings.hashMb());
        return id;
    }
}
