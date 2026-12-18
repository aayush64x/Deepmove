package app.deepmove.importer;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// All games of one player in one month, in the order they were played.
@JsonIgnoreProperties(ignoreUnknown = true)
record ChessComMonth(List<ChessComGame> games) {
}
