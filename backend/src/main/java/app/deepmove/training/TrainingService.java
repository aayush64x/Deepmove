package app.deepmove.training;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import app.deepmove.api.ApiException;
import app.deepmove.drills.DrillService;
import app.deepmove.insights.InsightsService;
import app.deepmove.practice.PracticeSchedule;
import app.deepmove.practice.PracticeService;
import app.deepmove.practice.PracticeService.ScheduledPosition;
import app.deepmove.time.LocalDays;
import app.deepmove.weaknesses.PlyKey;

// The Today plan and the streak (docs/contracts/training.md).
@Service
public class TrainingService {

    private final TrainingRepository trainingRepository;
    private final PracticeService practiceService;
    private final DrillService drillService;
    private final InsightsService insightsService;
    private final LocalDays localDays;

    public TrainingService(TrainingRepository trainingRepository, PracticeService practiceService,
            DrillService drillService, InsightsService insightsService, LocalDays localDays) {
        this.trainingRepository = trainingRepository;
        this.practiceService = practiceService;
        this.drillService = drillService;
        this.insightsService = insightsService;
        this.localDays = localDays;
    }

    // Makes and stores today's plan on the first call of the day.
    public TodayResponse today() {
        LocalDate today = localDays.today();
        List<ScheduledPosition> positions = practiceService.scheduledPositions(null);
        if (trainingRepository.findItems(today).isEmpty()) {
            List<PlannedItem> plan = TrainingPlanner.plan(positions, drillService.list(),
                    insightsService.getInsights().byPhase(), trainingRepository.findLatestRating(), today,
                    localDays.zone());
            trainingRepository.insertItems(today, plan);
        }
        int practiceDue = (int) positions.stream()
                .filter(item -> item.review().status().equals(PracticeSchedule.DUE))
                .count();
        return response(today, practiceDue);
    }

    public TodayResponse markDone(long itemId) {
        if (!trainingRepository.markDone(itemId, localDays.today())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "training_item_not_found",
                    "That item is not part of today's plan.");
        }
        return today();
    }

    private TodayResponse response(LocalDate today, int practiceDue) {
        ZoneId zone = localDays.zone();
        Set<PlyKey> triedToday = trainingRepository.findPositionsTried(today, zone);
        Set<String> drillsToday = trainingRepository.findDrillsFinished(today, zone);
        List<TrainingItem> items = trainingRepository.findItems(today).stream()
                .map(item -> new TrainingItem(item.id(), item.kind(), item.title(), item.reason(),
                        isDone(item, triedToday, drillsToday), item.gameId(), item.ply(), item.drillId(),
                        item.theme()))
                .toList();
        Set<LocalDate> trainingDays = trainingRepository.findTrainingDays(zone);
        return new TodayResponse(today, TrainingPlanner.streak(trainingDays, today), trainingDays.contains(today),
                practiceDue, items);
    }

    private static boolean isDone(TrainingRepository.StoredItem item, Set<PlyKey> triedToday,
            Set<String> drillsToday) {
        if (item.markedDone()) {
            return true;
        }
        return switch (item.kind()) {
            case TrainingPlanner.PRACTICE -> triedToday.contains(new PlyKey(item.gameId(), item.ply()));
            case TrainingPlanner.DRILL -> drillsToday.contains(item.drillId());
            default -> false;
        };
    }
}
