package app.deepmove.player;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import app.deepmove.api.ApiException;
import app.deepmove.api.ProfileRequest;
import app.deepmove.importer.ChessComClient;
import app.deepmove.importer.ChessComPlayer;

@Service
public class PlayerService {

    // Chess.com's time classes, fastest first.
    public static final List<String> TIME_CLASSES = List.of("bullet", "blitz", "rapid", "daily");

    private final PlayerRepository playerRepository;
    private final ChessComClient chessComClient;

    public PlayerService(PlayerRepository playerRepository, ChessComClient chessComClient) {
        this.playerRepository = playerRepository;
        this.chessComClient = chessComClient;
    }

    public PlayerProfile getProfile() {
        return playerRepository.findProfile();
    }

    // Saves the player only after Chess.com confirms they exist, using Chess.com's spelling so the
    // UI shows the name the way the player knows it. A username saved before is picked again with
    // its games kept; the settings sent now replace its old ones.
    public PlayerProfile saveProfile(ProfileRequest request) {
        String username = request.chesscomUsername() == null ? "" : request.chesscomUsername().trim();
        if (username.isEmpty()) {
            throw badRequest("username_required", "Enter your Chess.com username.");
        }
        List<String> timeClasses = checkTimeClasses(request.timeClasses());
        Integer ratingGoal = checkRatingGoal(request.ratingGoal());
        String timeZone = checkTimeZone(request.timeZone());

        Optional<ChessComPlayer> player = chessComClient.findPlayer(username);
        if (player.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "username_not_found",
                    "No Chess.com player named " + username + ".");
        }

        playerRepository.save(player.get().username(), timeClasses, ratingGoal, timeZone);
        return playerRepository.findProfile();
    }

    // Missing means the default; otherwise each one must be a Chess.com time class.
    // Returned in TIME_CLASSES order without repeats.
    private static List<String> checkTimeClasses(List<String> requested) {
        if (requested == null) {
            return PlayerProfile.DEFAULT_TIME_CLASSES;
        }
        if (requested.isEmpty() || !TIME_CLASSES.containsAll(requested)) {
            throw badRequest("invalid_time_classes", "Pick at least one of bullet, blitz, rapid or daily.");
        }
        return TIME_CLASSES.stream().filter(requested::contains).toList();
    }

    private static Integer checkRatingGoal(Integer ratingGoal) {
        if (ratingGoal != null && (ratingGoal < 100 || ratingGoal > 3500)) {
            throw badRequest("invalid_rating_goal", "The rating goal must be between 100 and 3500.");
        }
        return ratingGoal;
    }

    // An unknown zone falls back to the default instead of failing: the browser picks it, not the player.
    private static String checkTimeZone(String timeZone) {
        if (timeZone == null || timeZone.isBlank()) {
            return PlayerProfile.DEFAULT_TIME_ZONE;
        }
        try {
            return ZoneId.of(timeZone).getId();
        } catch (DateTimeException e) {
            return PlayerProfile.DEFAULT_TIME_ZONE;
        }
    }

    private static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
