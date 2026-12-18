package app.deepmove.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.analysis.AnalysisService;
import app.deepmove.analysis.AnalysisStatus;

// Engine analysis endpoints (docs/contracts/slice-2.md).
@RestController
@RequestMapping("/api")
public class AnalysisController {

    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    // 202 when the game was queued, 200 when it is already analyzed with the current engine settings.
    @PostMapping("/games/{id}/analysis")
    public ResponseEntity<AnalysisRequestResponse> requestAnalysis(@PathVariable long id) {
        String analysisStatus = analysisService.requestAnalysis(id);
        HttpStatus httpStatus = analysisStatus.equals("queued") ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(httpStatus).body(new AnalysisRequestResponse(id, analysisStatus));
    }

    @PostMapping("/analysis/queue-unanalyzed")
    public ResponseEntity<QueueUnanalyzedResponse> queueUnanalyzed() {
        int queued = analysisService.queueUnanalyzedGames();
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(new QueueUnanalyzedResponse(queued));
    }

    @PostMapping("/analysis/cancel")
    public CancelAnalysisResponse cancel() {
        return new CancelAnalysisResponse(analysisService.cancelAll());
    }

    @GetMapping("/analysis/status")
    public AnalysisStatus getStatus() {
        return analysisService.getStatus();
    }

    @PostMapping("/analysis/reclassify")
    public ReclassifyResponse reclassify() {
        return new ReclassifyResponse(analysisService.reclassifyAll());
    }
}
