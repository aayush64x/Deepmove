package app.deepmove.game;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import app.deepmove.pgn.ParsedPly;

// Reads and writes the `games` and `moves` tables.
// The app has a single player, so the list shows every game in the table.
@Repository
public class GameRepository {

    private static final String SUMMARY_COLUMNS = """
            id, played_at, url, player_color, white_username, black_username,
            white_rating, black_rating, player_result, result_reason, time_control,
            eco, opening_name, ply_count, analysis_status
            """;

    private final JdbcTemplate jdbcTemplate;

    public GameRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Stores the game and its moves together, so we never keep a game without its moves.
    // Returns false (and stores nothing) when this game was already imported.
    @Transactional
    public boolean insertGameWithMoves(NewGame game) {
        List<Long> insertedIds = jdbcTemplate.queryForList("""
                INSERT INTO games (
                    user_id, source, source_game_id, url, pgn, player_color,
                    white_username, black_username, white_rating, black_rating,
                    player_result, result_reason, time_class, time_control, rated,
                    eco, opening_name, played_at, ply_count, initial_fen)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (source, source_game_id) DO NOTHING
                RETURNING id
                """,
                Long.class,
                game.userId(), game.source(), game.sourceGameId(), game.url(), game.pgn(), game.playerColor(),
                game.whiteUsername(), game.blackUsername(), game.whiteRating(), game.blackRating(),
                game.playerResult(), game.resultReason(), game.timeClass(), game.timeControl(), game.rated(),
                game.eco(), game.openingName(), Timestamp.from(game.playedAt()), game.plies().size(),
                game.initialFen());

        // ON CONFLICT DO NOTHING returns no row when the game already exists.
        if (insertedIds.isEmpty()) {
            return false;
        }
        long gameId = insertedIds.get(0);

        List<Object[]> moveRows = new ArrayList<>();
        for (ParsedPly ply : game.plies()) {
            moveRows.add(new Object[] {
                    gameId, ply.ply(), ply.color(), ply.san(), ply.uci(),
                    ply.fenBefore(), ply.fenAfter(), ply.clockMs()
            });
        }
        jdbcTemplate.batchUpdate("""
                INSERT INTO moves (game_id, ply, color, san, uci, fen_before, fen_after, clock_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, moveRows);
        return true;
    }

    public long countGames() {
        Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM games", Long.class);
        return count == null ? 0 : count;
    }

    // Newest games first. `page` starts at 0.
    public List<GameSummary> findPage(int page, int size) {
        return jdbcTemplate.query(
                "SELECT " + SUMMARY_COLUMNS + " FROM games ORDER BY played_at DESC, id DESC LIMIT ? OFFSET ?",
                (resultSet, rowNumber) -> mapSummary(resultSet),
                size, (long) page * size);
    }

    public Optional<GameDetail> findDetail(long gameId) {
        List<GameSummary> summaries = jdbcTemplate.query(
                "SELECT " + SUMMARY_COLUMNS + " FROM games WHERE id = ?",
                (resultSet, rowNumber) -> mapSummary(resultSet),
                gameId);
        if (summaries.isEmpty()) {
            return Optional.empty();
        }

        String initialFen = jdbcTemplate.queryForObject(
                "SELECT initial_fen FROM games WHERE id = ?", String.class, gameId);
        List<GamePly> plies = jdbcTemplate.query(
                "SELECT ply, color, san, uci, fen_after, clock_ms FROM moves WHERE game_id = ? ORDER BY ply",
                (resultSet, rowNumber) -> new GamePly(
                        resultSet.getInt("ply"),
                        resultSet.getString("color"),
                        resultSet.getString("san"),
                        resultSet.getString("uci"),
                        resultSet.getString("fen_after"),
                        resultSet.getObject("clock_ms", Integer.class)),
                gameId);

        return Optional.of(GameDetail.of(summaries.get(0), initialFen, plies));
    }

    // The table stores white and black; the API speaks of the player and the opponent.
    private static GameSummary mapSummary(ResultSet resultSet) throws SQLException {
        String playerColor = resultSet.getString("player_color");
        boolean playerIsWhite = playerColor.equals("white");

        String whiteUsername = resultSet.getString("white_username");
        String blackUsername = resultSet.getString("black_username");
        Integer whiteRating = resultSet.getObject("white_rating", Integer.class);
        Integer blackRating = resultSet.getObject("black_rating", Integer.class);

        return new GameSummary(
                resultSet.getLong("id"),
                resultSet.getObject("played_at", OffsetDateTime.class).toInstant(),
                resultSet.getString("url"),
                playerColor,
                playerIsWhite ? whiteUsername : blackUsername,
                playerIsWhite ? whiteRating : blackRating,
                playerIsWhite ? blackUsername : whiteUsername,
                playerIsWhite ? blackRating : whiteRating,
                resultSet.getString("player_result"),
                resultSet.getString("result_reason"),
                resultSet.getString("time_control"),
                resultSet.getString("eco"),
                resultSet.getString("opening_name"),
                resultSet.getInt("ply_count"),
                resultSet.getString("analysis_status"));
    }
}
