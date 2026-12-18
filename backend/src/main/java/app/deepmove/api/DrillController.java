package app.deepmove.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.drills.DrillListItem;
import app.deepmove.drills.DrillMoveRequest;
import app.deepmove.drills.DrillMoveResponse;
import app.deepmove.drills.DrillService;
import app.deepmove.drills.DrillSessionResponse;

// Endgame and drill practice (docs/contracts/drills.md).
@RestController
@RequestMapping("/api/drills")
public class DrillController {

    private final DrillService drillService;

    public DrillController(DrillService drillService) {
        this.drillService = drillService;
    }

    @GetMapping
    public List<DrillListItem> list() {
        return drillService.list();
    }

    @PostMapping("/{drillId}/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    public DrillSessionResponse start(@PathVariable String drillId) {
        return drillService.start(drillId);
    }

    @PostMapping("/sessions/{sessionId}/moves")
    public DrillMoveResponse move(@PathVariable long sessionId, @RequestBody DrillMoveRequest request) {
        return drillService.move(sessionId, request);
    }
}
