package app.deepmove.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.game.GameDetail;
import app.deepmove.game.GameFilter;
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
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String color,
            @RequestParam(required = false) String moves,
            @RequestParam(required = false) String openingFamily) {
        // Out-of-range values are corrected instead of rejected: the UI only ever sends sensible ones.
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        // Filters from docs/contracts/openings.md; a blank value means no filter.
        GameFilter filter = new GameFilter(
                blankToNull(color), OpeningsController.parseMoves(moves), blankToNull(openingFamily));

        List<GameSummary> games = gameRepository.findPage(safePage, safeSize, filter);
        long totalGames = gameRepository.countGames(filter);
        return new GameListResponse(games, safePage, safeSize, totalGames);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    @GetMapping("/games/{id}")
    public GameDetail getGame(@PathVariable long id) {
        return gameRepository.findDetail(id).orElseThrow(() -> ApiException.gameNotFound(id));
    }
}
