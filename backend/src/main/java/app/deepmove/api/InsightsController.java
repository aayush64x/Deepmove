package app.deepmove.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.insights.InsightsResponse;
import app.deepmove.insights.InsightsService;

@RestController
@RequestMapping("/api")
public class InsightsController {

    private final InsightsService insightsService;

    public InsightsController(InsightsService insightsService) {
        this.insightsService = insightsService;
    }

    @GetMapping("/insights")
    public InsightsResponse getInsights() {
        return insightsService.getInsights();
    }
}
