package app.deepmove.pgn;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.board.Side;
import io.github.wolfraam.chessgame.move.Move;
import io.github.wolfraam.chessgame.notation.NotationType;
import io.github.wolfraam.chessgame.pgn.PGNComment;
import io.github.wolfraam.chessgame.pgn.PGNImporter;
import io.github.wolfraam.chessgame.pgn.PGNTag;

// Turns one PGN (as Chess.com sends it) into ply rows with SAN, UCI, FENs and clock times.
// The chessgame library knows the rules of chess; we only read its results.
@Component
public class PgnParser {

    // Chess.com writes the clock after each move as a comment like {[%clk 0:09:58.2]}.
    // The tenths of a second are optional.
    private static final Pattern CLOCK_PATTERN =
            Pattern.compile("\\[%clk (\\d+):(\\d{1,2}):(\\d{1,2})(?:\\.(\\d))?\\]");

    public ParsedGame parse(String pgn) {
        if (pgn == null || pgn.isBlank()) {
            throw new PgnParseException("PGN is empty");
        }

        ChessGame game = readSingleGame(pgn);
        List<ParsedPly> plies = replayMoves(game);

        String eco = game.getPGNData().getPGNTagValue(PGNTag.ECO);
        String ecoUrl = game.getPGNData().getPGNTagValue(PGNTag.ECO_URL);
        return new ParsedGame(eco, ecoUrl, game.getInitialFen(), plies);
    }

    // Package-private so tests can check the clock format directly.
    static Integer parseClockMs(String commentText) {
        if (commentText == null) {
            return null;
        }
        Matcher matcher = CLOCK_PATTERN.matcher(commentText);
        if (!matcher.find()) {
            return null;
        }
        int hours = Integer.parseInt(matcher.group(1));
        int minutes = Integer.parseInt(matcher.group(2));
        int seconds = Integer.parseInt(matcher.group(3));
        int tenths = matcher.group(4) == null ? 0 : Integer.parseInt(matcher.group(4));
        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + tenths * 100;
    }

    private ChessGame readSingleGame(String pgn) {
        List<ChessGame> games = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        PGNImporter importer = new PGNImporter();
        importer.setOnGame(games::add);
        importer.setOnError((message, exception) -> errors.add(message));
        try {
            importer.run(new ByteArrayInputStream(pgn.getBytes(StandardCharsets.UTF_8)));
        } catch (RuntimeException e) {
            throw new PgnParseException("Could not read PGN", e);
        }

        if (!errors.isEmpty()) {
            throw new PgnParseException("Could not read PGN: " + errors.get(0));
        }
        if (games.size() != 1) {
            throw new PgnParseException("Expected one game in the PGN but found " + games.size());
        }
        return games.get(0);
    }

    // Plays the moves again from the start so we can record the position before and after each one.
    private List<ParsedPly> replayMoves(ChessGame game) {
        List<Move> moves = game.getMoves();
        ChessGame board = new ChessGame(game.getInitialFen());
        List<ParsedPly> plies = new ArrayList<>();

        for (int index = 0; index < moves.size(); index++) {
            Move move = moves.get(index);
            String color = board.getSideToMove() == Side.WHITE ? "white" : "black";
            String san = board.getNotation(NotationType.SAN, move);
            String fenBefore = board.getFen();
            board.playMove(move);
            String fenAfter = board.getFen();
            Integer clockMs = findClockAfterMove(game, index);

            plies.add(new ParsedPly(index + 1, color, san, move.toUci(), fenBefore, fenAfter, clockMs));
        }
        return plies;
    }

    private Integer findClockAfterMove(ChessGame game, int moveIndex) {
        List<PGNComment> comments = game.getPGNData().getPGNCommentsAfter(moveIndex);
        if (comments == null) {
            return null;
        }
        for (PGNComment comment : comments) {
            Integer clockMs = parseClockMs(comment.getText());
            if (clockMs != null) {
                return clockMs;
            }
        }
        return null;
    }
}
