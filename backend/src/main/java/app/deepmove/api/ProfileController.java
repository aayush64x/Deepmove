package app.deepmove.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.player.PlayerProfile;
import app.deepmove.player.PlayerService;

@RestController
@RequestMapping("/api")
public class ProfileController {

    private final PlayerService playerService;

    public ProfileController(PlayerService playerService) {
        this.playerService = playerService;
    }

    @GetMapping("/profile")
    public PlayerProfile getProfile() {
        return playerService.getProfile();
    }

    @PutMapping("/profile")
    public PlayerProfile saveProfile(@RequestBody ProfileRequest request) {
        return playerService.saveUsername(request.chesscomUsername());
    }
}
