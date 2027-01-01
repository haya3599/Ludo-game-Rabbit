package Model;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * One in-memory practice run. The script supplies positions and random inputs,
 * never destinations. Game still decides legality, turn order and outcomes.
 */
public final class TutorialSession {

    public enum Lesson {
        RELEASE, CAPTURE, PASS, STAR, BUILD, BLOCK, QUESTION, SURPRISE, BONUS, LANE, WIN
    }

    public enum Phase {
        ROLL, ROLLING, SELECT, MOVING, ANSWER, RESOLVING, FEEDBACK, COMPLETE, CLOSED
    }

    private static final List<GameConfig.Slot> PLAYERS = List.of(
            new GameConfig.Slot("Ruby", PlayerColor.RED),
            new GameConfig.Slot("Finn", PlayerColor.BLUE));
    private static final Question PRACTICE = new Question(Difficulty.EASY,
            "Which Regular roll lets a piece leave its castle?",
            List.of("A 1", "A 3", "A 6", "Any roll"), 2);

    private Lesson lesson = Lesson.RELEASE;
    private Phase phase = Phase.ROLL;
    private Game game;
    private boolean correct;

    public TutorialSession() {
        // Seed 11 puts a star eight steps from Red, leaving the capture square clear.
        game = create(Difficulty.EASY, 11, Dice.scripted(6, 4, 3, 4, 4, 5), null);
        placeBlue(0, 4);
    }

    private Game create(Difficulty difficulty, int seed, GameDie regular, GameDie multiplier) {
        var players = MatchSetup.createPlayers(new GameConfig(PLAYERS, difficulty), new Random(seed));
        // The first surprise draw from this private stream is the UltraBoost bonus.
        return new Game(players, regular, multiplier, Dice.scripted(4), new Random(9),
                (level, random) -> PRACTICE);
    }

    private void placeBlue(int index, int redProgress) {
        BoardGeometry board = game.getBoardGeometry();
        int target = board.getTrackIndex(PlayerColor.RED, redProgress);
        int progress = IntStream.range(0, board.getHomeEntryProgress(PlayerColor.BLUE))
                .filter(p -> board.getTrackIndex(PlayerColor.BLUE, p) == target)
                .findFirst().orElseThrow();
        game.getPlayers().get(1).getPieces().get(index).placeAtProgress(progress);
    }

    private void prepareLesson() {
        switch (lesson) {
            case BUILD -> {
                placeBlue(0, 7);
                placeBlue(1, 11);
            }
            case QUESTION -> {
                // Seed 604 places a green question at 6 and a surprise at 11.
                // Either answer leaves a legal route from 7 or 5 to the same surprise.
                game = create(Difficulty.MEDIUM, 604, () -> switch (lesson) {
                    case QUESTION -> 6;
                    case SURPRISE -> correct ? 4 : 6;
                    case BONUS -> 2;
                    default -> throw new IllegalStateException("Unexpected practice roll");
                }, Dice.scripted(2, 2));
                firstPiece().placeAtProgress(0);
            }
            case LANE -> {
                game = create(Difficulty.HARD, 1, Dice.scripted(6, 2), Dice.scripted(2, 6));
                Piece last = firstPiece();
                last.placeAtProgress(game.getBoardGeometry().getHomeEntryProgress(PlayerColor.RED) - 3);
                game.getCurrentPlayer().getPieces().stream().skip(1)
                        .forEach(piece -> piece.placeAtProgress(piece.maxProgress()));
            }
            default -> { } // Continue the previous position and turn.
        }
    }

    public Game game() { return game; }
    public Lesson lesson() { return lesson; }
    public Phase phase() { return phase; }
    public boolean answeredCorrectly() { return correct; }

    private Piece firstPiece() {
        return game.getCurrentPlayer().getPieces().get(0);
    }

    public Piece target() {
        return phase == Phase.SELECT ? firstPiece() : null;
    }

    public boolean roll() {
        if (phase != Phase.ROLL || !game.roll().isAccepted()) return false;
        phase = Phase.ROLLING;
        return true;
    }

    public boolean select(Piece piece) {
        if (phase != Phase.SELECT || piece != target() || game.move(piece) != ActionResult.OK) return false;
        phase = Phase.MOVING;
        return true;
    }

    public boolean answer(int choice) {
        if (phase != Phase.ANSWER) return false;
        Question question = game.getPendingQuestion();
        if (game.answerQuestion(choice) != ActionResult.OK) return false;
        correct = question.isCorrect(choice);
        phase = Phase.RESOLVING;
        return true;
    }

    /** Only the corresponding presentation completion may release an input lock. */
    public void presented(Phase finished) {
        if (phase != finished) return;
        phase = switch (finished) {
            case ROLLING -> game.isMovePending() ? Phase.SELECT : Phase.FEEDBACK;
            case MOVING, RESOLVING -> game.getPendingQuestion() != null ? Phase.ANSWER : Phase.FEEDBACK;
            case FEEDBACK -> {
                if (game.isOver()) yield Phase.COMPLETE;
                lesson = Lesson.values()[lesson.ordinal() + 1];
                prepareLesson();
                yield Phase.ROLL;
            }
            default -> phase;
        };
    }

    public void close() {
        phase = Phase.CLOSED;
    }
}
