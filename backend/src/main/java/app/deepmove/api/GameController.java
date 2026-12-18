package app.deepmove.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.game.GameDetail;
import app.deepmove.game.GameRepository;
import app.deepmove.game.GameSummary;

@RestController
@RequestMapping("/api")
public class GameController {

    // Keeps one request from loading the whole table.
    private static final int MAX_PAGE_SIZE = 100;

    private final GameRepository gameRepository;

    public GameController(GameRepository gameRepository) {
        this.gameRepository = gameRepository;
    }

    @GetMapping("/games")
    public GameListResponse listGames(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        // Out-of-range values are corrected instead of rejected: the UI only ever sends sensible ones.
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        List<GameSummary> games = gameRepository.findPage(safePage, safeSize);
        long totalGames = gameRepository.countGames();
        return new GameListResponse(games, safePage, safeSize, totalGames);
    }

    @GetMapping("/games/{id}")
    public GameDetail getGame(@PathVariable long id) {
        return gameRepository.findDetail(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "game_not_found",
                        "Game " + id + " does not exist."));
    }
}
