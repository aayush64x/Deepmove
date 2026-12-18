package app.deepmove.api;

import java.util.List;

import app.deepmove.game.GameSummary;

public record GameListResponse(List<GameSummary> games, int page, int size, long totalGames) {
}
