package app.deepmove.importer;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import app.deepmove.game.GameRepository;
import app.deepmove.game.NewGame;
import app.deepmove.pgn.ParsedGame;
import app.deepmove.pgn.PgnParseException;
import app.deepmove.pgn.PgnParser;

// Turns one Chess.com game into rows in `games` and `moves`.
@Component
public class GameImporter {

    private static final Logger log = LoggerFactory.getLogger(GameImporter.class);

    // Chess.com result codes that mean the game was drawn.
    private static final Set<String> DRAW_CODES = Set.of(
            "agreed", "repetition", "stalemate", "insufficient", "50move", "timevsinsufficient");

    private final PgnParser pgnParser;
    private final GameRepository gameRepository;

    public GameImporter(PgnParser pgnParser, GameRepository gameRepository) {
        this.pgnParser = pgnParser;
        this.gameRepository = gameRepository;
    }

    // Returns the id of the added game, or empty when the game was skipped
    // (already imported, or a PGN we cannot read).
    public Optional<Long> importGame(long userId, String username, ChessComGame game) {
        String playerColor = findPlayerColor(username, game);
        if (playerColor == null) {
            log.warn("Skipping game {}: {} played neither side", game.uuid(), username);
            return Optional.empty();
        }

        ParsedGame parsedGame;
        try {
            parsedGame = pgnParser.parse(game.pgn());
        } catch (PgnParseException e) {
            log.warn("Skipping game {}: PGN could not be parsed", game.uuid(), e);
            return Optional.empty();
        }

        NewGame newGame = buildNewGame(userId, playerColor, game, parsedGame);
        return gameRepository.insertGameWithMoves(newGame);
    }

    private NewGame buildNewGame(long userId, String playerColor, ChessComGame game, ParsedGame parsedGame) {
        ChessComGamePlayer player = playerColor.equals("white") ? game.white() : game.black();
        ChessComGamePlayer opponent = playerColor.equals("white") ? game.black() : game.white();

        String playerResult = toPlayerResult(player.result());
        // When the player won, their own code is just "win"; the opponent's code says how the game ended.
        String resultReason = playerResult.equals("win") ? opponent.result() : player.result();

        return new NewGame(
                userId,
                "chesscom",
                game.uuid(),
                game.url(),
                game.pgn(),
                playerColor,
                game.white().username(),
                game.black().username(),
                game.white().rating(),
                game.black().rating(),
                playerResult,
                resultReason,
                game.timeClass(),
                game.timeControl(),
                game.rated(),
                parsedGame.eco(),
                openingNameFromEcoUrl(parsedGame.ecoUrl()),
                Instant.ofEpochSecond(game.endTime()),
                parsedGame.initialFen(),
                parsedGame.plies());
    }

    // Chess.com may change the case of a username, so compare without case.
    static String findPlayerColor(String username, ChessComGame game) {
        if (username.equalsIgnoreCase(game.white().username())) {
            return "white";
        }
        if (username.equalsIgnoreCase(game.black().username())) {
            return "black";
        }
        return null;
    }

    static String toPlayerResult(String chessComResultCode) {
        if ("win".equals(chessComResultCode)) {
            return "win";
        }
        if (DRAW_CODES.contains(chessComResultCode)) {
            return "draw";
        }
        return "loss";
    }

    // "https://www.chess.com/openings/Italian-Game" becomes "Italian Game".
    // Chess.com sometimes adds moves to the name ("...-3.Bc4"); we keep them as they are.
    static String openingNameFromEcoUrl(String ecoUrl) {
        if (ecoUrl == null || ecoUrl.isBlank()) {
            return null;
        }
        String lastSegment = ecoUrl.substring(ecoUrl.lastIndexOf('/') + 1);
        if (lastSegment.isBlank()) {
            return null;
        }
        return lastSegment.replace('-', ' ');
    }
}
