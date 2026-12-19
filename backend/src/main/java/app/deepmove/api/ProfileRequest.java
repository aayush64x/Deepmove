package app.deepmove.api;

import java.util.List;

// Only chesscomUsername is required; the settings fall back to defaults (docs/contracts/players.md).
public record ProfileRequest(String chesscomUsername, List<String> timeClasses, Integer ratingGoal, String timeZone) {
}
