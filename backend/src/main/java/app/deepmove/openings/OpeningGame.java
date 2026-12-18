package app.deepmove.openings;

import java.util.List;

// One of the player's games with its first 20 plies. `result` is from the player's side.
record OpeningGame(String result, List<OpeningPly> plies) {

    // Whether the game has a current analysis (its plies then all have a winLoss).
    boolean analyzed() {
        return plies.stream().anyMatch(ply -> ply.winLoss() != null);
    }

    // Whether the game's first moves are exactly `moves` (SAN).
    boolean startsWith(List<String> moves) {
        if (plies.size() < moves.size()) {
            return false;
        }
        for (int i = 0; i < moves.size(); i++) {
            if (!plies.get(i).san().equals(moves.get(i))) {
                return false;
            }
        }
        return true;
    }
}
