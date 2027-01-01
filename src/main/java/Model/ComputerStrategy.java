package Model;

import java.util.Comparator;
import java.util.Random;

/** Scores only moves already validated by the game, without simulating random events. */
public final class ComputerStrategy {
    private final Random random;
    private final double accuracy;

    public ComputerStrategy() {
        this(new Random(), 0.65);
    }

    public ComputerStrategy(Random random, double accuracy) {
        if (!(accuracy >= 0 && accuracy <= 1)) throw new IllegalArgumentException("Invalid accuracy");
        this.random = random;
        this.accuracy = accuracy;
    }

    public int answer(Question question) {
        int correct = question.getCorrectChoice();
        if (random.nextDouble() < accuracy) return correct;
        int other = random.nextInt(question.getChoices().size() - 1);
        return other < correct ? other : other + 1;
    }

    public Piece choosePiece(Game game) {
        var moves = game.pendingMoves();
        if (moves.isEmpty()) {
            // Retreat the opponent closest to finishing.
            return game.getLegalPieces().stream()
                    .min(Comparator.comparingInt(p -> p.maxProgress() - p.getProgress())).orElseThrow();
        }
        return moves.keySet().stream().max(Comparator.comparingInt(
                piece -> score(game, piece, moves.get(piece).destination()))).orElseThrow();
    }

    private int score(Game game, Piece piece, int destination) {
        if (destination == piece.maxProgress()) return 1000;
        BoardGeometry board = game.getBoardGeometry();
        Player owner = piece.getOwner();
        PlayerColor color = owner.getColor();
        int progress = 40 * destination / piece.maxProgress();
        if (destination >= board.getHomeEntryProgress(color)) return 260 + progress;

        int index = board.getTrackIndex(color, destination);
        boolean safe = board.isProtectedSquare(index);
        int value = progress + (safe ? 55 : 0);
        if (piece.getLocation() == PieceLocation.CASTLE) value += 130;
        boolean threatened = false;
        for (Player player : game.getPlayers()) {
            for (Piece other : player.getPieces()) {
                if (other == piece || other.getLocation() != PieceLocation.TRACK) continue;
                if (other.getTrackIndex() == index) {
                    if (player == owner) return value + 90; // form a Double Block
                    if (!safe) return value + 320;
                }
                // Estimate short-range exposure along the opponent's own route.
                if (safe || player == owner) continue;
                int limit = Math.min(other.getProgress() + 6, board.getHomeEntryProgress(player.getColor()) - 1);
                for (int step = other.getProgress() + 1; step <= limit; step++) {
                    if (board.getTrackIndex(player.getColor(), step) == index) threatened = true;
                }
            }
        }
        return threatened ? value - 80 : value;
    }
}
