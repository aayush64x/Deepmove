package db.migration;

import java.util.List;
import java.util.Map;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import app.deepmove.game.OpeningFamily;

// Adds games.opening_family and fills it for games imported before it existed.
// Written in Java so the backfill uses the exact rule the importer uses (OpeningFamily.of).
public class V7__games_opening_family extends BaseJavaMigration {

    @Override
    public void migrate(Context context) {
        JdbcTemplate jdbcTemplate =
                new JdbcTemplate(new SingleConnectionDataSource(context.getConnection(), true));

        jdbcTemplate.execute("ALTER TABLE games ADD COLUMN opening_family text");

        List<Map<String, Object>> games =
                jdbcTemplate.queryForList("SELECT id, opening_name FROM games WHERE opening_name IS NOT NULL");
        for (Map<String, Object> game : games) {
            jdbcTemplate.update("UPDATE games SET opening_family = ? WHERE id = ?",
                    OpeningFamily.of((String) game.get("opening_name")), game.get("id"));
        }
    }
}
