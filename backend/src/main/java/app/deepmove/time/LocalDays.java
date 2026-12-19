package app.deepmove.time;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.stereotype.Component;

import app.deepmove.player.PlayerRepository;

// The current player's own calendar: "today" and day boundaries for practice reviews, the Today plan
// and the streak (docs/contracts/training.md), and time of day on the Insights page.
// The zone is the player's setting (docs/contracts/players.md), read on every call.
@Component
public class LocalDays {

    private final PlayerRepository playerRepository;

    public LocalDays(PlayerRepository playerRepository) {
        this.playerRepository = playerRepository;
    }

    public ZoneId zone() {
        return ZoneId.of(playerRepository.findProfile().timeZone());
    }

    public LocalDate today() {
        return LocalDate.now(zone());
    }
}
