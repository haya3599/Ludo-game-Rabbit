package Model;

import Controller.GameplayController;
import View.GameScreen;
import View.BoardPanel;
import View.GameScreenObserver;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JButton;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static Model.BoardGeometry.SpecialSquare.SURPRISE;
import static Model.Game.PendingExtraRoll.NONE;
import static Model.Game.PendingExtraRoll.SIX;
import static Model.GameplayEvent.Type.*;
import static org.junit.jupiter.api.Assertions.*;

class RoyalTurnPresentationTest {
    private static final GameConfig CONFIG = new GameConfig(List.of(
            new GameConfig.Slot("Ruby", PlayerColor.RED), new GameConfig.Slot("Sapphire", PlayerColor.BLUE)),
            Difficulty.MEDIUM);

    @Test
    void opponentQuestionAndChainedBonusKeepTheAffectedPlayerAndResumeTheOriginalSix() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Chain chain = opponentQuestionBeforeSurprise();
            var draws = List.of(1, 9).iterator();
            Game game = new Game(chain.players(), Dice.scripted(6, 5, 1), Dice.scripted(2), Dice.scripted(1),
                    new Random() {
                        @Override
                        public int nextInt(int bound) {
                            return draws.next();
                        }
                    }, (difficulty, random) -> new Question(difficulty, "Choose A",
                            List.of("A", "B", "C", "D"), 0));
            Player original = game.getCurrentPlayer();
            Player opponent = game.getPlayers().get(1);
            Piece mover = original.getPieces().get(0);
            Piece target = opponent.getPieces().get(0);
            mover.placeAtProgress(chain.originalLanding() - 6);
            target.placeAtProgress(chain.questionProgress() + 3);

            List<Player> notifiedOwners = new ArrayList<>();
            game.addObserver(state -> notifiedOwners.add(state.getCurrentPlayer()));
            GameScreen screen = new GameScreen(game.getPlayers(), game.getBoardGeometry());
            GameScreenObserver observer = new GameScreenObserver(screen);
            game.addObserver(observer);

            assertTrue(game.roll().isMovePending());
            assertEquals(NONE, game.getPendingExtraRoll());
            assertEquals(ActionResult.OK, game.move(mover));
            assertEquals(List.of(target), game.getLegalPieces());
            assertSame(original, cue(game, SURPRISE_POSITIVE).affectedPlayer());

            assertEquals(ActionResult.OK, game.move(target));
            assertSame(original, game.getCurrentPlayer());
            assertSame(opponent, game.getQuestionPlayer());
            assertSame(opponent, cue(game, QUESTION).affectedPlayer());
            assertSame(opponent, cue(game, SURPRISE_NEGATIVE).affectedPlayer());
            assertFalse(game.roll().isAccepted());

            assertEquals(ActionResult.OK, game.answerQuestion(game.getPendingQuestion().getCorrectChoice()));
            assertSame(opponent, cue(game, CORRECT).affectedPlayer());
            GameplayEvent.Cue bonus = cue(game, SURPRISE_POSITIVE);
            assertSame(opponent, bonus.affectedPlayer());
            assertEquals(RoyalOutcome.Kind.EXTRA_ROLL, bonus.royalOutcome().kind());
            assertEquals(Game.PendingExtraRoll.SURPRISE, game.getPendingExtraRoll());
            assertSame(opponent, game.getCurrentPlayer());
            observer.refresh();
            assertTrue(hasLabel(screen, "UltraBoost"));
            assertFalse(hasLabel(screen, "Boost"));

            assertFalse(game.roll().isMovePending());
            assertEquals("UltraBoost", game.getLastMultiplierDieName());
            assertSame(original, game.getCurrentPlayer());
            assertEquals(SIX, game.getPendingExtraRoll());
            observer.refresh();
            assertTrue(hasLabel(screen, "Boost"));
            assertEquals(List.of(original, original, original, opponent, original), notifiedOwners);
        });
    }

    @Test
    void controllerPresentsTheBonusHandoffWhileLockedAndRestoresTheOriginalTurn() throws Exception {
        List<Player> players = MatchSetup.createPlayers(CONFIG, new Random(1));
        var draws = List.of(1, 9).iterator();
        Game game = new Game(players, Dice.scripted(6, 5, 1), Dice.scripted(2), Dice.scripted(1),
                new Random() {
                    @Override public int nextInt(int bound) { return draws.next(); }
                });
        Player original = players.get(0);
        Player opponent = players.get(1);
        Piece mover = original.getPieces().get(0);
        Piece target = opponent.getPieces().get(0);
        BoardGeometry geometry = game.getBoardGeometry();
        int landing = IntStream.range(7, geometry.getHomeEntryProgress(original.getColor()))
                .filter(progress -> square(geometry, original.getColor(), progress) == SURPRISE)
                .findFirst().orElseThrow();
        mover.placeAtProgress(landing - 6);
        target.placeAtProgress(30);
        assertEquals(SURPRISE, square(geometry, opponent.getColor(), 27));

        var castleField = BoardPanel.class.getDeclaredField("activeCastle");
        castleField.setAccessible(true);
        var bonusReady = new CountDownLatch(1);
        var restored = new CountDownLatch(1);
        GameScreen[] holder = new GameScreen[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                GameScreen screen = new GameScreen(players, geometry);
                holder[0] = screen;
                new GameplayController(game, screen);
                JButton roll = rollButton(screen);
                roll.doClick(0);
                clickPiece(screen, mover);
                roll.addPropertyChangeListener("enabled", event -> {
                    if (Boolean.TRUE.equals(event.getNewValue())) {
                        if (game.getCurrentPlayer() == opponent) bonusReady.countDown();
                        if (game.getCurrentPlayer() == original) restored.countDown();
                    }
                });

                clickPiece(screen, target);
                assertSame(opponent, game.getCurrentPlayer());
                assertTrue(hasLabel(screen, "Sapphire"));
                assertEquals(PlayerColor.BLUE, activeCastle(screen, castleField));
                assertTrue(hasLabel(screen, "UltraBoost"));
                assertTrue(hasMessage(screen, "Sapphire, roll the Regular and UltraBoost dice for your bonus roll."));
                assertFalse(roll.isEnabled());
                roll.doClick(0);
                assertEquals(Game.PendingExtraRoll.SURPRISE, game.getPendingExtraRoll());
                assertEquals(1, bonusReady.getCount());
            });

            assertTrue(bonusReady.await(5, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                GameScreen screen = holder[0];
                assertTrue(rollButton(screen).isEnabled());
                roll(screen);
                assertSame(original, game.getCurrentPlayer());
                assertEquals("UltraBoost", game.getLastMultiplierDieName());
                assertEquals(SIX, game.getPendingExtraRoll());
                assertFalse(rollButton(screen).isEnabled());
            });

            assertTrue(restored.await(5, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                GameScreen screen = holder[0];
                assertTrue(hasLabel(screen, "Ruby"));
                assertEquals(PlayerColor.RED, activeCastle(screen, castleField));
                assertTrue(hasLabel(screen, "Boost"));
                assertTrue(hasMessage(screen, "Roll the dice."));
                assertTrue(rollButton(screen).isEnabled());
            });
        } finally {
            if (holder[0] != null) SwingUtilities.invokeAndWait(() -> holder[0].setVisible(false));
        }
    }

    private static PlayerColor activeCastle(GameScreen screen, java.lang.reflect.Field field) {
        try {
            return (PlayerColor) field.get(board(screen));
        } catch (IllegalAccessException exception) {
            throw new AssertionError(exception);
        }
    }

    @Test
    void pendingMediumBonusKeepsTheInstructionThroughAPieceClick() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Chain chain = opponentQuestionBeforeSurprise();
            Game game = new Game(chain.players(), Dice.scripted(1), Dice.scripted(2), Dice.scripted(1),
                    new Random() {
                        @Override public int nextInt(int bound) { return 9; }
                    });
            Piece piece = game.getCurrentPlayer().getPieces().get(0);
            piece.placeAtProgress(chain.originalLanding() - 1);
            GameScreen screen = new GameScreen(game.getPlayers(), game.getBoardGeometry());
            new GameplayController(game, screen);

            roll(screen);
            clickPiece(screen, piece);
            assertEquals(Game.PendingExtraRoll.SURPRISE, game.getPendingExtraRoll());
            assertTrue(hasLabel(screen, "UltraBoost"));
            assertFalse(hasLabel(screen, "Boost: 2"));
            assertTrue(hasMessage(screen, "Ruby, roll the Regular and UltraBoost dice for your bonus roll."));

            clickPiece(screen, piece);
            assertTrue(hasMessage(screen, "Ruby, roll the Regular and UltraBoost dice for your bonus roll."));
            assertEquals(Game.PendingExtraRoll.SURPRISE, game.getPendingExtraRoll());
        });
    }

    @Test
    void ordinarySixKeepsTheMediumBoostDisplayAndDoesNotAnnounceASurpriseBonus() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Game game = Game.start(CONFIG, Dice.scripted(6), Dice.scripted(2), new Random(1));
            Player player = game.getCurrentPlayer();
            GameScreen screen = new GameScreen(game.getPlayers(), game.getBoardGeometry());
            new GameplayController(game, screen);
            roll(screen);
            clickPiece(screen, player.getPieces().get(0));

            assertEquals(SIX, game.getPendingExtraRoll());
            assertSame(player, game.getCurrentPlayer());
            assertEquals(1, game.getTurnNumber());
            assertFalse(hasMessage(screen, "Ruby, roll the Regular and UltraBoost dice for your bonus roll."));
            assertTrue(hasLabel(screen, "Boost: 2"));
        });
    }

    private static GameplayEvent.Cue cue(Game game, GameplayEvent.Type type) {
        return game.getActionEvents().stream().filter(GameplayEvent.Cue.class::isInstance)
                .map(GameplayEvent.Cue.class::cast).filter(event -> event.type() == type)
                .findFirst().orElseThrow();
    }

    private static void roll(GameScreen screen) {
        rollButton(screen).doClick(0);
    }

    private static JButton rollButton(GameScreen screen) {
        return descendants(screen).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> button.getText().endsWith("Roll Dice")).findFirst().orElseThrow();
    }

    private static void clickPiece(GameScreen screen, Piece piece) {
        BoardPanel board = board(screen);
        int cell = 40;
        int padding = 12;
        int size = piece.getOwner().getBoardGeometry().getGridSize() * cell + padding * 2;
        board.setSize(size, size);
        GridPoint position = BoardGeometry.cellFor(piece);
        board.dispatchEvent(new MouseEvent(board, MouseEvent.MOUSE_CLICKED, 0, 0,
                padding + position.column() * cell + cell / 2,
                padding + position.row() * cell + cell / 2, 1, false, MouseEvent.BUTTON1));
    }

    private static BoardPanel board(GameScreen screen) {
        return descendants(screen).filter(BoardPanel.class::isInstance)
                .map(BoardPanel.class::cast).findFirst().orElseThrow();
    }

    private static boolean hasMessage(GameScreen screen, String message) {
        return descendants(screen).filter(JTextArea.class::isInstance).map(JTextArea.class::cast)
                .anyMatch(area -> message.equals(area.getText()));
    }

    private static Stream<Component> descendants(Component component) {
        if (component instanceof Container container) {
            return Stream.concat(Stream.of(component), Arrays.stream(container.getComponents())
                    .flatMap(RoyalTurnPresentationTest::descendants));
        }
        return Stream.of(component);
    }

    private static Chain opponentQuestionBeforeSurprise() {
        for (int seed = 0; seed < 100; seed++) {
            List<Player> players = MatchSetup.createPlayers(CONFIG, new Random(seed));
            BoardGeometry board = players.get(0).getBoardGeometry();
            int originalLanding = 7;
            while (originalLanding < board.getHomeEntryProgress(PlayerColor.RED)
                    && square(board, PlayerColor.RED, originalLanding) != SURPRISE) {
                originalLanding++;
            }
            if (originalLanding == board.getHomeEntryProgress(PlayerColor.RED)) continue;
            for (int progress = 4; progress < board.getHomeEntryProgress(PlayerColor.BLUE) - 4; progress++) {
                var marker = square(board, PlayerColor.BLUE, progress);
                if (marker == null) continue;
                int reward = switch (marker) {
                    case EASY_QUESTION -> 1;
                    case MEDIUM_QUESTION -> 2;
                    case HARD_QUESTION -> 3;
                    case STAR, SURPRISE -> 0;
                };
                if (reward > 0 && square(board, PlayerColor.BLUE, progress + reward) == SURPRISE) {
                    return new Chain(players, originalLanding, progress);
                }
            }
        }
        throw new AssertionError("No seeded board has the required question and surprise chain.");
    }

    private static BoardGeometry.SpecialSquare square(BoardGeometry board, PlayerColor color, int progress) {
        return board.getSpecialSquare(board.getTrackIndex(color, progress));
    }

    private static boolean hasLabel(Component component, String text) {
        return descendants(component).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .anyMatch(label -> text.equals(label.getText()));
    }

    private record Chain(List<Player> players, int originalLanding, int questionProgress) {}

}
