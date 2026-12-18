package app.deepmove.pgn;

// Thrown when a PGN cannot be read or contains an illegal move.
public class PgnParseException extends RuntimeException {

    public PgnParseException(String message) {
        super(message);
    }

    public PgnParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
