package app.deepmove.importer;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import tools.jackson.databind.json.JsonMapper;

// Loads the recorded Chess.com responses in src/test/resources/chesscom.
// The month holds, oldest first: a 600 win as white (checkmate), a 180 blitz draw,
// a 600 chess960 game, and a 600 win as black (with a promotion and castling).
public final class ChessComFixtures {

    public static final String USERNAME = "DeepmoveTester";
    public static final String NEWEST_ARCHIVE = "https://api.chess.com/pub/player/deepmovetester/games/2026/12";
    public static final String OLDER_ARCHIVE = "https://api.chess.com/pub/player/deepmovetester/games/2026/11";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ChessComFixtures() {
    }

    public static List<String> archiveUrls() {
        return read("/chesscom/archives.json", ChessComArchives.class).archives();
    }

    public static List<ChessComGame> december2026Games() {
        return read("/chesscom/month-2026-12.json", ChessComMonth.class).games();
    }

    public static ChessComGame gameWithUuid(String uuid) {
        for (ChessComGame game : december2026Games()) {
            if (game.uuid().equals(uuid)) {
                return game;
            }
        }
        throw new IllegalArgumentException("No fixture game " + uuid);
    }

    private static <T> T read(String path, Class<T> type) {
        try (InputStream input = ChessComFixtures.class.getResourceAsStream(path)) {
            return JSON.readValue(input, type);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read fixture " + path, e);
        }
    }
}
