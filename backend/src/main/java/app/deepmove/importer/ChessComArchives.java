package app.deepmove.importer;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// The list of monthly archive URLs for a player, oldest month first.
@JsonIgnoreProperties(ignoreUnknown = true)
record ChessComArchives(List<String> archives) {
}
