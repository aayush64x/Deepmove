package app.deepmove.player;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import app.deepmove.api.ApiException;
import app.deepmove.importer.ChessComClient;
import app.deepmove.importer.ChessComPlayer;

@Service
public class PlayerService {

    private final PlayerRepository playerRepository;
    private final ChessComClient chessComClient;

    public PlayerService(PlayerRepository playerRepository, ChessComClient chessComClient) {
        this.playerRepository = playerRepository;
        this.chessComClient = chessComClient;
    }

    public PlayerProfile getProfile() {
        return playerRepository.findProfile();
    }

    // Saves the username only after Chess.com confirms the player exists,
    // using Chess.com's spelling so the UI shows the name the way the player knows it.
    public PlayerProfile saveUsername(String enteredUsername) {
        String username = enteredUsername == null ? "" : enteredUsername.trim();
        if (username.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "username_required",
                    "Enter your Chess.com username.");
        }

        Optional<ChessComPlayer> player = chessComClient.findPlayer(username);
        if (player.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "username_not_found",
                    "No Chess.com player named " + username + ".");
        }

        playerRepository.saveUsername(player.get().username());
        return playerRepository.findProfile();
    }
}
