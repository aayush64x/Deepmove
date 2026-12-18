package app.deepmove.importer;

import java.util.List;

// The answer to a conditional month fetch (ChessComClient.fetchMonth).
// When `notModified` is true Chess.com answered 304: `games` is empty and the headers are null,
// so the caller keeps what it stored before.
public record MonthFetchResult(boolean notModified, List<ChessComGame> games, String etag, String lastModified) {

    public static MonthFetchResult notModifiedResult() {
        return new MonthFetchResult(true, List.of(), null, null);
    }
}
