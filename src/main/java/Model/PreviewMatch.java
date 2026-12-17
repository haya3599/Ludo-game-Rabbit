package Model;

import java.util.List;
import java.util.Random;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

/** In-memory positions for the development effects launcher. Moves still go through Game. */
public enum PreviewMatch {
    RESULTS(Difficulty.EASY, 1),
    DICE(Difficulty.MEDIUM, 6),
    GLOW(Difficulty.EASY, 4),
    MOVEMENT(Difficulty.EASY, 6),
    CAPTURE(Difficulty.EASY, 4),
    BLOCK_FORMED(Difficulty.EASY, 4),
    BLOCK_BROKEN(Difficulty.EASY, 4),
    CORRECT(Difficulty.MEDIUM, 2),
    INCORRECT(Difficulty.MEDIUM, 2),
    SURPRISE_BONUS(Difficulty.MEDIUM, 2),
    SURPRISE_RETREAT(Difficulty.MEDIUM, 2),
    HOME(Difficulty.EASY, 3),
    PLAYER_FINISHED(Difficulty.EASY, 3);

    private static final List<GameConfig.Slot> SAMPLE_PLAYERS = List.of(
            new GameConfig.Slot("Maya Cohen", PlayerColor.RED),
            new GameConfig.Slot("Daniel Levi", PlayerColor.BLUE),
            new GameConfig.Slot("Noa Ben-David", PlayerColor.GREEN),
            new GameConfig.Slot("Omar Haddad", PlayerColor.YELLOW));

    private final Difficulty difficulty;
    private final int roll;

    PreviewMatch(Difficulty difficulty, int roll) {
        this.difficulty = difficulty;
        this.roll = roll;
    }

    public Game create() {
        GameConfig config = new GameConfig(SAMPLE_PLAYERS, difficulty);
        int eventDraw = switch (this) {
            case SURPRISE_BONUS -> 9;
            case SURPRISE_RETREAT -> 2;
            default -> 0;
        };
        Random eventRandom = new Random(1) {
            @Override public int nextInt(int bound) { return Math.floorMod(eventDraw, bound); }
        };
        Game game = new Game(MatchSetup.createPlayers(config, new Random(1)), () -> roll,
                difficulty == Difficulty.EASY ? null : () -> 2, () -> 5, eventRandom);
        Player player = game.getCurrentPlayer();
        Piece mover = player.getPieces().get(0);
        switch (this) {
            case RESULTS -> completeMatch(game);
            case DICE -> { }
            case GLOW -> {
                mover.placeAtProgress(7);
                player.getPieces().get(1).placeAtProgress(17);
                player.getPieces().get(2).placeAtProgress(27);
            }
            case MOVEMENT -> mover.placeAtProgress(sharedLanding(player, roll) - roll);
            case CAPTURE -> arrangeCapture(game, mover);
            case BLOCK_FORMED, BLOCK_BROKEN -> {
                int landing = sharedLanding(player, roll);
                int stack = this == BLOCK_FORMED ? landing : landing - roll;
                mover.placeAtProgress(landing - roll);
                player.getPieces().get(1).placeAtProgress(stack);
            }
            case CORRECT, INCORRECT -> {
                int landing = findProgress(player, 8, progress -> square(player, progress) == BoardGeometry.SpecialSquare.EASY_QUESTION
                        && square(player, progress - 1) == null && square(player, progress + 1) == null);
                mover.placeAtProgress(landing - roll);
            }
            case SURPRISE_BONUS, SURPRISE_RETREAT -> {
                int landing = findProgress(player, 8, progress -> square(player, progress) == BoardGeometry.SpecialSquare.SURPRISE);
                mover.placeAtProgress(landing - roll);
            }
            case HOME, PLAYER_FINISHED -> placeNearFinish(player, roll, this == PLAYER_FINISHED);
        }
        if (this != RESULTS && this != DICE && (!game.roll().isMovePending() || !game.getLegalPieces().contains(mover))) {
            throw new IllegalStateException("Invalid effects preview position: " + this);
        }
        return game;
    }

    public int answer(Question question) {
        boolean correct = this == CORRECT;
        return IntStream.range(0, question.getChoices().size())
                .filter(index -> question.isCorrect(index) == correct).findFirst().orElseThrow();
    }

    private void arrangeCapture(Game game, Piece mover) {
        Player player = mover.getOwner();
        Player opponent = game.getPlayers().get(1);
        BoardGeometry board = player.getBoardGeometry();
        int landing = sharedLanding(player, roll);
        int target = board.getTrackIndex(player.getColor(), landing);
        int victim = findProgress(opponent, 0, progress -> board.getTrackIndex(opponent.getColor(), progress) == target);
        mover.placeAtProgress(landing - roll);
        opponent.getPieces().get(0).placeAtProgress(victim);
    }

    private static int sharedLanding(Player player, int steps) {
        BoardGeometry board = player.getBoardGeometry();
        PlayerColor color = player.getColor();
        return findProgress(player, steps + 5, progress -> !board.isProtectedSquare(board.getTrackIndex(color, progress)));
    }

    private static BoardGeometry.SpecialSquare square(Player player, int progress) {
        BoardGeometry board = player.getBoardGeometry();
        return board.getSpecialSquare(board.getTrackIndex(player.getColor(), progress));
    }

    private static int findProgress(Player player, int first, IntPredicate eligible) {
        return IntStream.range(first, player.getBoardGeometry().getHomeEntryProgress(player.getColor()) - 1)
                .filter(eligible).findFirst().orElseThrow();
    }

    private static void placeNearFinish(Player player, int steps, boolean finalPiece) {
        Piece mover = player.getPieces().get(0);
        mover.placeAtProgress(mover.maxProgress() - steps);
        if (finalPiece) {
            player.getPieces().stream().skip(1).forEach(piece -> piece.placeAtProgress(piece.maxProgress()));
        }
    }

    private static void completeMatch(Game game) {
        List<Player> players = game.getPlayers();
        for (Player player : players.subList(0, players.size() - 1)) {
            placeNearFinish(player, 1, true);
            if (!game.roll().isMovePending() || game.move(player.getPieces().get(0)) != ActionResult.OK) {
                throw new IllegalStateException("Could not complete the preview match");
            }
        }
    }
}
