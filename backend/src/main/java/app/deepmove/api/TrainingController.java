package app.deepmove.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.training.TodayResponse;
import app.deepmove.training.TrainingService;

// The Today plan (docs/contracts/training.md).
@RestController
@RequestMapping("/api/training")
public class TrainingController {

    private final TrainingService trainingService;

    public TrainingController(TrainingService trainingService) {
        this.trainingService = trainingService;
    }

    @GetMapping("/today")
    public TodayResponse today() {
        return trainingService.today();
    }

    @PostMapping("/items/{id}/done")
    public TodayResponse markDone(@PathVariable long id) {
        return trainingService.markDone(id);
    }
}
