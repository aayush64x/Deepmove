package app.deepmove.importer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// The part of Chess.com's player response we use. Chess.com sends many more fields; we ignore them.
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChessComPlayer(String username) {
}
