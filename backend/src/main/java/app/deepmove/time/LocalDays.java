package app.deepmove.time;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// The player's own calendar: "today" and day boundaries for practice reviews, the Today plan and
// the streak (docs/contracts/training.md). Same zone as the Insights page.
@Component
public class LocalDays {

    private final ZoneId zone;

    public LocalDays(@Value("${deepmove.insights.time-zone:America/Chicago}") String timeZone) {
        this.zone = ZoneId.of(timeZone);
    }

    public ZoneId zone() {
        return zone;
    }

    public LocalDate today() {
        return LocalDate.now(zone);
    }
}
