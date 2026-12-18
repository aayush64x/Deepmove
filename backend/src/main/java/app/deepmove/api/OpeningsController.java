package app.deepmove.api;

import java.util.Arrays;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.openings.OpeningTreeResponse;
import app.deepmove.openings.OpeningTreeService;

@RestController
@RequestMapping("/api")
public class OpeningsController {

    private static final int MAX_MOVES = 20;

    private final OpeningTreeService openingTreeService;

    public OpeningsController(OpeningTreeService openingTreeService) {
        this.openingTreeService = openingTreeService;
    }

    @GetMapping("/openings/tree")
    public OpeningTreeResponse tree(
            @RequestParam(required = false) String color,
            @RequestParam(required = false) String moves) {
        if (!"white".equals(color) && !"black".equals(color)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_color", "color must be white or black.");
        }
        List<String> moveList = parseMoves(moves);
        if (moveList.size() > MAX_MOVES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_moves",
                    "The opening tree covers the first " + MAX_MOVES + " moves (10 per side).");
        }
        return openingTreeService.tree(color, moveList);
    }

    // "e4,e5" becomes [e4, e5]; missing or empty is the start position. Shared with the games filter.
    static List<String> parseMoves(String moves) {
        if (moves == null || moves.isBlank()) {
            return List.of();
        }
        return Arrays.stream(moves.split(",")).map(String::trim).filter(move -> !move.isEmpty()).toList();
    }
}
