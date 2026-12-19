package app.deepmove.summary;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import app.deepmove.classification.ClassifierSettings;
import app.deepmove.player.PlayerRepository;

// The numbers behind GET /api/summary. Like the games list (GameRepository), it reads a game's
// current analysis only: move_analyses of the game's analysis config and the current classifier
// version, and only the player's own moves.
// Only the current player's games count (docs/contracts/players.md).
@Repository
public class SummaryRepository {

    private final JdbcTemplate jdbcTemplate;
    private final PlayerRepository playerRepository;
    private final int classifierVersion;

    public SummaryRepository(JdbcTemplate jdbcTemplate, ClassifierSettings classifierSettings,
            PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.playerRepository = playerRepository;
        this.classifierVersion = classifierSettings.version();
    }

    public WinLossRecord findRecord() {
        return jdbcTemplate.queryForObject("""
                SELECT count(*) FILTER (WHERE player_result = 'win') AS wins,
                       count(*) FILTER (WHERE player_result = 'loss') AS losses,
                       count(*) FILTER (WHERE player_result = 'draw') AS draws
                FROM games
                WHERE user_id = ?
                """,
                (resultSet, rowNumber) -> new WinLossRecord(
                        resultSet.getInt("wins"),
                        resultSet.getInt("losses"),
                        resultSet.getInt("draws")),
                playerRepository.findUserId());
    }

    // One row per analyzed game, most recently played first.
    // The inner joins leave out games without labels for the current classifier version
    // (not analyzed yet, or waiting for POST /api/analysis/reclassify).
    public List<AnalyzedGameStats> findAnalyzedGamesNewestFirst() {
        return jdbcTemplate.query("""
                SELECT g.id,
                       count(*) AS player_moves,
                       sum(ma.win_loss) AS total_win_loss,
                       count(*) FILTER (WHERE ma.label = 'blunder') AS blunders,
                       count(*) FILTER (WHERE ma.label = 'mistake') AS mistakes,
                       count(*) FILTER (WHERE ma.label = 'inaccuracy') AS inaccuracies
                FROM games g
                JOIN move_analyses ma
                     ON ma.game_id = g.id AND ma.config_id = g.analysis_config_id AND ma.classifier_version = ?
                JOIN moves m
                     ON m.game_id = ma.game_id AND m.ply = ma.ply AND m.color = g.player_color
                WHERE g.user_id = ?
                GROUP BY g.id, g.played_at
                ORDER BY g.played_at DESC, g.id DESC
                """,
                (resultSet, rowNumber) -> new AnalyzedGameStats(
                        resultSet.getLong("id"),
                        resultSet.getInt("player_moves"),
                        resultSet.getDouble("total_win_loss"),
                        resultSet.getInt("blunders"),
                        resultSet.getInt("mistakes"),
                        resultSet.getInt("inaccuracies")),
                classifierVersion, playerRepository.findUserId());
    }

    // Every imported game, oldest first.
    public List<PlayedGame> findGamesOldestFirst() {
        return jdbcTemplate.query("""
                SELECT id, played_at, player_result FROM games WHERE user_id = ? ORDER BY played_at, id
                """,
                (resultSet, rowNumber) -> new PlayedGame(
                        resultSet.getLong("id"),
                        resultSet.getObject("played_at", OffsetDateTime.class).toInstant(),
                        resultSet.getString("player_result").equals("win")),
                playerRepository.findUserId());
    }

    // The first try of each local day on each practice position, as the review schedule counts them.
    public List<CountedTry> findCountedPracticeTries(ZoneId zone) {
        return jdbcTemplate.query("""
                SELECT DISTINCT ON (game_id, ply, day) created_at, result
                FROM (SELECT pa.*, (pa.created_at AT TIME ZONE ?)::date AS day
                      FROM practice_attempts pa
                      JOIN games g ON g.id = pa.game_id
                      WHERE g.user_id = ?) tries
                ORDER BY game_id, ply, day, created_at, id
                """,
                (resultSet, rowNumber) -> new CountedTry(
                        resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                        !resultSet.getString("result").equals("miss")),
                zone.getId(), playerRepository.findUserId());
    }

    // The player's moves labelled blunder with the largest win loss first. The engine's best move
    // belongs to the position before the move (ply - 1); pv_san starts with it.
    public List<BiggestBlunder> findBiggestBlunders(int limit) {
        return jdbcTemplate.query("""
                SELECT g.id AS game_id, ma.ply, m.san, before_eval.pv_san, ma.win_loss, g.played_at,
                       CASE WHEN g.player_color = 'white' THEN g.black_username ELSE g.white_username END
                           AS opponent_username
                FROM move_analyses ma
                JOIN games g
                     ON g.id = ma.game_id AND g.analysis_config_id = ma.config_id
                JOIN moves m
                     ON m.game_id = ma.game_id AND m.ply = ma.ply AND m.color = g.player_color
                LEFT JOIN position_evals before_eval
                     ON before_eval.game_id = ma.game_id AND before_eval.ply = ma.ply - 1
                    AND before_eval.config_id = ma.config_id
                WHERE ma.classifier_version = ? AND ma.label = 'blunder' AND g.user_id = ?
                ORDER BY ma.win_loss DESC, g.played_at DESC, ma.ply
                LIMIT ?
                """,
                (resultSet, rowNumber) -> new BiggestBlunder(
                        resultSet.getLong("game_id"),
                        resultSet.getInt("ply"),
                        resultSet.getString("san"),
                        firstMove(resultSet.getString("pv_san")),
                        resultSet.getDouble("win_loss"),
                        resultSet.getObject("played_at", OffsetDateTime.class).toInstant(),
                        resultSet.getString("opponent_username")),
                classifierVersion, playerRepository.findUserId(), limit);
    }

    // Oldest game first. Games without a rating for the player are left out: there is nothing to plot.
    public List<RatingPoint> findRatingHistory() {
        return jdbcTemplate.query("""
                SELECT played_at, rating, time_class
                FROM (
                    SELECT id, played_at, time_class,
                           CASE WHEN player_color = 'white' THEN white_rating ELSE black_rating END AS rating
                    FROM games
                    WHERE user_id = ?
                ) player_ratings
                WHERE rating IS NOT NULL
                ORDER BY played_at, id
                """,
                (resultSet, rowNumber) -> new RatingPoint(
                        resultSet.getObject("played_at", OffsetDateTime.class).toInstant(),
                        resultSet.getInt("rating"),
                        resultSet.getString("time_class")),
                playerRepository.findUserId());
    }

    // "Nf3 Nc6 O-O" gives "Nf3". Null or blank (a position with no moves) gives null.
    private static String firstMove(String pvSan) {
        if (pvSan == null || pvSan.isBlank()) {
            return null;
        }
        return pvSan.trim().split(" ")[0];
    }
}
