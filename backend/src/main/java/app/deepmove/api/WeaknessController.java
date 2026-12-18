package app.deepmove.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.weaknesses.MotifScanner;
import app.deepmove.weaknesses.ScanResponse;
import app.deepmove.weaknesses.WeaknessService;
import app.deepmove.weaknesses.WeaknessesResponse;

// Weakness tracking (docs/contracts/weaknesses.md).
@RestController
@RequestMapping("/api/weaknesses")
public class WeaknessController {

    private final WeaknessService weaknessService;
    private final MotifScanner motifScanner;

    public WeaknessController(WeaknessService weaknessService, MotifScanner motifScanner) {
        this.weaknessService = weaknessService;
        this.motifScanner = motifScanner;
    }

    @GetMapping
    public WeaknessesResponse getWeaknesses() {
        return weaknessService.profile();
    }

    // Rescans every analyzed game. Needs no engine.
    @PostMapping("/scan")
    public ScanResponse scan() {
        return motifScanner.scanAll();
    }
}
