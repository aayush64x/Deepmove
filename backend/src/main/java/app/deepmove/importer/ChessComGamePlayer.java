package app.deepmove.importer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// One side of a Chess.com game. `result` is Chess.com's code for this player,
// for example "win", "checkmated", "resigned", "timeout" or "agreed".
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChessComGamePlayer(String username, int rating, String result) {
}
