package app.deepmove.importer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

// One game from a Chess.com monthly archive. `endTime` is in epoch seconds.
// `rules` is "chess" for standard games ("chess960", "bughouse", ... for variants).
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChessComGame(
        String url,
        String pgn,
        @JsonProperty("time_control") String timeControl,
        @JsonProperty("end_time") long endTime,
        boolean rated,
        String uuid,
        @JsonProperty("time_class") String timeClass,
        String rules,
        ChessComGamePlayer white,
        ChessComGamePlayer black) {
}
