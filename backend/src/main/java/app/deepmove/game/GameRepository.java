package app.deepmove.game;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import app.deepmove.classification.ClassifierSettings;
import app.deepmove.engine.Eval;
import app.deepmove.pgn.ParsedPly;
import app.deepmove.player.PlayerRepository;
import app.deepmove.weaknesses.MotifRepository;
import app.deepmove.weaknesses.MoveMotif;
import app.deepmove.weaknesses.PlyKey;

// Reads and writes the `games` and `moves` tables.
// Reads return only the current player's games (docs/contracts/players.md).
@Repository
public class GameRepository {

    // Columns of GameSummary, plus the player's mistake counts from the game's current analysis
    // (its analysis config and the current classifier version). Callers add WHERE / ORDER BY.
    private static final String SUMMARY_SELECT = """
            SELECT g.id, g.played_at, g.url, g.player_color, g.white_username, g.black_username,
                   g.white_rating, g.black_rating, g.player_result, g.result_reason, g.time_control,
                   g.eco, g.opening_name, g.opening_family, g.ply_count, g.analysis_status, g.analysis_config_id,
                   counts.inaccuracies, counts.mistakes, counts.blunders
            FROM games g
            LEFT JOIN LATERAL (
                SELECT count(*) FILTER (WHERE ma.label = 'inaccuracy') AS inaccuracies,
                       count(*) FILTER (WHERE ma.label = 'mistake') AS mistakes,
                       count(*) FILTER (WHERE ma.label = 'blunder') AS blunders
                FROM move_analyses ma
                JOIN moves m ON m.game_id = ma.game_id AND m.ply = ma.ply
                WHERE ma.game_id = g.id
                  AND ma.config_id = g.analysis_config_id
                  AND ma.classifier_version = ?
                  AND m.color = g.player_color
            ) counts ON true
            """;

    // One row per ply with its analysis, if any. Move k is played from position k-1 and leads to
    // position k, so the eval after the move is position k, and the engine's best move (what should
    // have been played instead) belongs to position k-1.
    private static final String PLIES_SELECT = """
            SELECT m.ply, m.color, m.san, m.uci, m.fen_after, m.clock_ms,
                   after_eval.cp AS after_cp, after_eval.mate AS after_mate,
                   before_eval.best_uci, before_eval.pv_san,
                   ma.win_before, ma.win_after, ma.win_loss, ma.label, ma.flags
            FROM moves m
            JOIN games g ON g.id = m.game_id
            LEFT JOIN position_evals after_eval
                   ON after_eval.game_id = m.game_id AND after_eval.ply = m.ply
                  AND after_eval.config_id = g.analysis_config_id
            LEFT JOIN position_evals before_eval
                   ON before_eval.game_id = m.game_id AND before_eval.ply = m.ply - 1
                  AND before_eval.config_id = g.analysis_config_id
            LEFT JOIN move_analyses ma
                   ON ma.game_id = m.game_id AND ma.ply = m.ply
                  AND ma.config_id = g.analysis_config_id AND ma.classifier_version = ?
            WHERE m.game_id = ?
            ORDER BY m.ply
            """;

    private final JdbcTemplate jdbcTemplate;
    private final MotifRepository motifRepository;
    private final PlayerRepository playerRepository;
    private final int classifierVersion;

    public GameRepository(JdbcTemplate jdbcTemplate, ClassifierSettings classifierSettings,
            MotifRepository motifRepository, PlayerRepository playerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.motifRepository = motifRepository;
        this.playerRepository = playerRepository;
        // Labels are read for the current classifier version only (see POST /api/analysis/reclassify).
        this.classifierVersion = classifierSettings.version();
    }

    // Stores the game and its moves together, so we never keep a game without its moves.
    // Returns the new game's id, or empty (and stores nothing) when this game was already imported.
    @Transactional
    public Optional<Long> insertGameWithMoves(NewGame game) {
        List<Long> insertedIds = jdbcTemplate.queryForList("""
                INSERT INTO games (
                    user_id, source, source_game_id, url, pgn, player_color,
                    white_username, black_username, white_rating, black_rating,
                    player_result, result_reason, time_class, time_control, rated,
                    eco, opening_name, opening_family, played_at, ply_count, initial_fen)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id, source, source_game_id) DO NOTHING
                RETURNING id
                """,
                Long.class,
                game.userId(), game.source(), game.sourceGameId(), game.url(), game.pgn(), game.playerColor(),
                game.whiteUsername(), game.blackUsername(), game.whiteRating(), game.blackRating(),
                game.playerResult(), game.resultReason(), game.timeClass(), game.timeControl(), game.rated(),
                game.eco(), game.openingName(), OpeningFamily.of(game.openingName()), Timestamp.from(game.playedAt()), game.plies().size(),
                game.initialFen());

        // ON CONFLICT DO NOTHING returns no row when the game already exists.
        if (insertedIds.isEmpty()) {
            return Optional.empty();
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
        return Optional.of(gameId);
    }

    public long countGames(GameFilter filter) {
        List<Object> arguments = new ArrayList<>();
        String where = whereClause(filter, arguments);
        Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM games g" + where, Long.class,
                arguments.toArray());
        return count == null ? 0 : count;
    }

    // Newest games first. `page` starts at 0.
    public List<GameSummary> findPage(int page, int size, GameFilter filter) {
        List<Object> arguments = new ArrayList<>();
        arguments.add(classifierVersion);
        String where = whereClause(filter, arguments);
        arguments.add(size);
        arguments.add((long) page * size);
        return jdbcTemplate.query(
                SUMMARY_SELECT + where + " ORDER BY g.played_at DESC, g.id DESC LIMIT ? OFFSET ?",
                (resultSet, rowNumber) -> mapSummary(resultSet),
                arguments.toArray());
    }

    // " WHERE ..." for the current player and the filters that are set, adding their values to `arguments`.
    private String whereClause(GameFilter filter, List<Object> arguments) {
        List<String> conditions = new ArrayList<>();
        conditions.add("g.user_id = ?");
        arguments.add(playerRepository.findUserId());
        if (filter.color() != null) {
            conditions.add("g.player_color = ?");
            arguments.add(filter.color());
        }
        if (filter.openingFamily() != null) {
            conditions.add("g.opening_family = ?");
            arguments.add(filter.openingFamily());
        }
        if (!filter.moves().isEmpty()) {
            // The game's first N moves joined with commas must equal the filter's. SAN has no commas.
            conditions.add("""
                    (SELECT string_agg(m.san, ',' ORDER BY m.ply) FROM moves m
                     WHERE m.game_id = g.id AND m.ply <= ?) = ?""");
            arguments.add(filter.moves().size());
            arguments.add(String.join(",", filter.moves()));
        }
        return " WHERE " + String.join(" AND ", conditions);
    }

    public Optional<GameDetail> findDetail(long gameId) {
        List<GameSummary> summaries = jdbcTemplate.query(
                SUMMARY_SELECT + " WHERE g.id = ? AND g.user_id = ?",
                (resultSet, rowNumber) -> mapSummary(resultSet),
                classifierVersion, gameId, playerRepository.findUserId());
        if (summaries.isEmpty()) {
            return Optional.empty();
        }

        String initialFen = jdbcTemplate.queryForObject(
                "SELECT initial_fen FROM games WHERE id = ?", String.class, gameId);
        List<GamePly> plies = jdbcTemplate.query(
                PLIES_SELECT,
                (resultSet, rowNumber) -> mapPly(resultSet),
                classifierVersion, gameId);

        return Optional.of(GameDetail.of(summaries.get(0), initialFen, findInitialEval(gameId), withMotifs(gameId, plies)));
    }

    // Adds the tactical motifs to the analyzed plies.
    private List<GamePly> withMotifs(long gameId, List<GamePly> plies) {
        Map<PlyKey, List<MoveMotif>> motifs = motifRepository.findMotifs(List.of(gameId));
        return plies.stream()
                .map(ply -> ply.analysis() == null ? ply : new GamePly(ply.ply(), ply.color(), ply.san(), ply.uci(),
                        ply.fenAfter(), ply.clockMs(),
                        ply.analysis().withMotifs(motifs.getOrDefault(new PlyKey(gameId, ply.ply()), List.of()))))
                .toList();
    }

    // The eval of position 0 (the start position) from the game's current analysis, or null.
    private Eval findInitialEval(long gameId) {
        List<Eval> evals = jdbcTemplate.query("""
                SELECT pe.cp, pe.mate
                FROM position_evals pe
                JOIN games g ON g.id = pe.game_id AND g.analysis_config_id = pe.config_id
                WHERE pe.game_id = ? AND pe.ply = 0
                """,
                (resultSet, rowNumber) -> new Eval(
                        resultSet.getObject("cp", Integer.class),
                        resultSet.getObject("mate", Integer.class)),
                gameId);
        return evals.isEmpty() ? null : evals.get(0);
    }

    private static GamePly mapPly(ResultSet resultSet) throws SQLException {
        return new GamePly(
                resultSet.getInt("ply"),
                resultSet.getString("color"),
                resultSet.getString("san"),
                resultSet.getString("uci"),
                resultSet.getString("fen_after"),
                resultSet.getObject("clock_ms", Integer.class),
                mapPlyAnalysis(resultSet));
    }

    // Null when the move has no label yet (not analyzed, or not reclassified for this version).
    private static PlyAnalysis mapPlyAnalysis(ResultSet resultSet) throws SQLException {
        String label = resultSet.getString("label");
        if (label == null) {
            return null;
        }

        Eval evalAfter = new Eval(
                resultSet.getObject("after_cp", Integer.class),
                resultSet.getObject("after_mate", Integer.class));

        // pv_san is "Nf3 Nc6 O-O": the first move is the best move itself. Empty in a position with no moves.
        String pvSan = resultSet.getString("pv_san");
        List<String> bestLine = new ArrayList<>();
        if (pvSan != null && !pvSan.isBlank()) {
            bestLine = List.of(pvSan.trim().split(" "));
        }
        String bestSan = bestLine.isEmpty() ? null : bestLine.get(0);

        List<String> flags = new ArrayList<>();
        Array flagsArray = resultSet.getArray("flags");
        if (flagsArray != null) {
            flags = List.of((String[]) flagsArray.getArray());
        }

        return new PlyAnalysis(
                evalAfter,
                resultSet.getString("best_uci"),
                bestSan,
                bestLine,
                resultSet.getDouble("win_before"),
                resultSet.getDouble("win_after"),
                resultSet.getDouble("win_loss"),
                label,
                flags,
                List.of());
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
                resultSet.getString("opening_family"),
                resultSet.getInt("ply_count"),
                resultSet.getString("analysis_status"),
                mapPlayerMistakes(resultSet));
    }

    // Null when the game has no analysis yet.
    private static PlayerMistakes mapPlayerMistakes(ResultSet resultSet) throws SQLException {
        if (resultSet.getObject("analysis_config_id") == null) {
            return null;
        }
        return new PlayerMistakes(
                resultSet.getInt("inaccuracies"),
                resultSet.getInt("mistakes"),
                resultSet.getInt("blunders"));
    }
}
