package app.deepmove.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.practice.PracticeCheckRequest;
import app.deepmove.practice.PracticeCheckResponse;
import app.deepmove.practice.PracticePosition;
import app.deepmove.practice.PracticeService;

// Retry mistakes (docs/contracts/practice.md).
@RestController
@RequestMapping("/api/practice")
public class PracticeController {

    private final PracticeService practiceService;

    public PracticeController(PracticeService practiceService) {
        this.practiceService = practiceService;
    }

    // `limit` above 100 is treated as 100. `motif` keeps only positions with that tactical motif.
    @GetMapping("/positions")
    public List<PracticePosition> getPositions(@RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String motif) {
        return practiceService.findPositions(limit, motif);
    }

    @PostMapping("/check")
    public PracticeCheckResponse check(@RequestBody PracticeCheckRequest request) {
        return practiceService.check(request);
    }
}
