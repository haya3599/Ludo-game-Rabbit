package Controller;

import Model.ActionResult;
import Model.ComputerStrategy;
import Model.Game;
import Model.Game.PendingExtraRoll;
import Model.GameplayEvent;
import Model.GameHistoryCsvStore;
import Model.Piece;
import Model.Player;
import Model.Question;
import Model.RollOutcome;
import View.AudioManager.Sound;
import View.GameScreen;
import View.GameScreenObserver;

import javax.swing.SwingUtilities;
import java.awt.Color;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.ToIntBiFunction;

import static View.GameScreen.SquareEffect.*;

/**
 * Runs each model action once and presents its results before accepting another
 * input.
 */
public final class GameplayController {
    private static final Color GOLD = new Color(246, 183, 50);

    private final Game game;
    private final GameScreen screen;
    private final GameScreenObserver observer;
    private final GameplayPresentation presentation;
    private final ToIntBiFunction<Question, Player> chooseAnswer;
    private final GameHistoryCsvStore history;
    private final ComputerStrategy strategy = new ComputerStrategy();
    private boolean historySubmitted;
    private boolean computerAction;
    private boolean busy;
    private boolean stopped;

    public GameplayController(Game game, GameScreen screen) {
        this(game, screen, screen::askQuestion);
    }

    public GameplayController(Game game, GameScreen screen, GameHistoryCsvStore history) {
        this(game, screen, screen::askQuestion, history);
    }

    GameplayController(Game game, GameScreen screen,
            ToIntBiFunction<Question, Player> chooseAnswer) {
        this(game, screen, chooseAnswer, null);
    }

    private GameplayController(Game game, GameScreen screen,
            ToIntBiFunction<Question, Player> chooseAnswer, GameHistoryCsvStore history) {
        this.game = game;
        this.screen = screen;
        this.chooseAnswer = chooseAnswer;
        this.history = history;

        this.observer = new GameScreenObserver(screen);
        this.presentation = new GameplayPresentation(game, screen, () -> stopped, cue -> {
            // AI events already have board feedback. A modal Continue button would stall autoplay.
            if (!computerAction && (cue.affectedPlayer() == null || !cue.affectedPlayer().isComputer())) {
                screen.showRoyalEvent(cue);
            }
        });
        game.addObserver(observer);

        screen.setOnRoll(this::roll);
        screen.setOnPieceSelected(this::selectPiece);

        screen.setOnDeactivated(() -> {
            stopped = true;
            game.removeObserver(observer);
        });

        observer.update(game);
        observer.refresh();
        screen.setMessage("Roll the dice.");
    }

    void startPresentation() {
        screen.startMatchPresentation();
        screen.announceTurn(game.getCurrentPlayer());
    }

    void requestLeave(BooleanSupplier confirm, Runnable navigate) {
        screen.pausePresentation();
        if (game.isOver() || confirm.getAsBoolean()) {
            navigate.run();
        } else if (!stopped) {
            screen.resumePresentation();
        }
    }

    void roll() {
        if (!game.getCurrentPlayer().isComputer()) performRoll();
    }

    private void performRoll() {
        if (busy || stopped || game.isOver())
            return;
        int previousTurn = game.getTurnNumber();
        RollOutcome outcome = game.roll();
        if (!outcome.isAccepted()) {
            screen.setMessage(outcome.getMessage());
            return;
        }

        lockInput();
        screen.setMessage("Rolling dice\u2026");
        screen.sound(Sound.DICE_ROLL);
        screen.playRoll(outcome.getDiceRoll(), game.getLastMultiplierDieName(), () -> {
            if (stopped)
                return;
            screen.sound(Sound.DICE_SETTLE);
            if (outcome.getValue() == 6)
                screen.sound(Sound.SIX);
            if (outcome.isCanceled()) {
                screen.notifyPlayer("Three consecutive sixes \u2014 turn passed.", GOLD);
            } else if (!outcome.isMovePending()) {
                screen.sound(Sound.NO_MOVE);
                screen.notifyPlayer("No legal moves.", GOLD);
            }
            finishPresentation(previousTurn, outcome.getMessage());
        });
    }

    void selectPiece(Piece piece) {
        if (!game.getDecisionPlayer().isComputer()) performMove(piece);
    }

    private void performMove(Piece piece) {
        if (busy || stopped || game.isOver() || game.getPendingExtraRoll() == PendingExtraRoll.SURPRISE)
            return;
        int previousTurn = game.getTurnNumber();
        screen.beginMovement();
        computerAction = game.getDecisionPlayer().isComputer();
        ActionResult result = game.move(piece);
        if (result != ActionResult.OK) {
            screen.endMovement();
            screen.setMessage(result.getMessage());
            return;
        }

        lockInput();
        screen.setMessage("Moving piece\u2026");
        screen.sound(Sound.SELECT);
        List<GameplayEvent> events = game.getActionEvents();
        for (GameplayEvent event : events) {
            if (event instanceof GameplayEvent.Motion motion) {
                screen.flashSquare(motion.path().get(0), GOLD, SPARKS, 440);
                break;
            }
        }
        presentAction(events, previousTurn);
    }

    private void presentAction(List<GameplayEvent> events, int previousTurn) {
        if (game.isOver()) {
            screen.freezeTime();
            saveCompletedGame();
        }
        presentation.play(events, () -> {
            screen.endMovement();
            if (game.getPendingQuestion() != null) {
                answerQuestion(previousTurn);
            } else {
                finishPresentation(previousTurn, game.getMoveMessage());
            }
        });
    }

    private void saveCompletedGame() {
        if (history == null || historySubmitted) return;
        historySubmitted = true;
        var timestamp = LocalDateTime.now();
        var difficulty = game.getBoardGeometry().getDifficulty();
        var rankings = game.getRankings().stream().map(Player::getName).toList();
        long durationSeconds = screen.getElapsedSeconds();
        Runnable markSaveFinished = history.registerPendingSave();
        screen.setHistorySaving(true);
        // The save belongs to the completed match and continues after the board closes.
        Thread save = new Thread(() -> {
            try {
                history.saveCompletedGame(difficulty, timestamp, rankings, durationSeconds);
            } catch (IOException | RuntimeException exception) {
                System.getLogger(GameplayController.class.getName())
                        .log(System.Logger.Level.WARNING, "Could not save completed game to history.", exception);
                SwingUtilities.invokeLater(screen::showHistorySaveFailure);
            } finally {
                markSaveFinished.run();
                SwingUtilities.invokeLater(() -> screen.setHistorySaving(false));
            }
        }, "ludo-history-save");
        save.setDaemon(false);
        try {
            save.start();
        } catch (RuntimeException | Error exception) {
            markSaveFinished.run();
            screen.setHistorySaving(false);
            throw exception;
        }
    }

    private void answerQuestion(int previousTurn) {
        Question question = game.getPendingQuestion();
        Player respondent = game.getQuestionPlayer();
        String message = game.getMoveMessage();
        screen.setMessage(message.isEmpty() ? respondent.getName() + ", choose an answer." : message);
        if (respondent.isComputer()) {
            screen.setMessage(respondent.getName() + " is answering a question.");
            screen.waitForPresentation(screen.scaled(650), () -> {
                if (!stopped) submitAnswer(strategy.answer(question), previousTurn);
            });
            return;
        }
        submitAnswer(chooseAnswer.applyAsInt(question, respondent), previousTurn);
    }

    private void submitAnswer(int answer, int previousTurn) {
        if (stopped || answer < 0)
            return;
        screen.beginMovement();
        computerAction = game.getQuestionPlayer().isComputer();
        game.answerQuestion(answer);
        presentAction(game.getActionEvents(), previousTurn);
    }

    private void finishPresentation(int previousTurn, String message) {
        if (game.isOver()) {
            screen.waitForPresentation(screen.motionEnabled() ? 1_150 : 0,
                    () -> screen.showResults(game.getRankings()));
            return;
        }
        boolean bonusReady = game.getPendingExtraRoll() == PendingExtraRoll.SURPRISE;
        if (bonusReady) {
            message = bonusRollInstruction();
        }
        if (game.getTurnNumber() != previousTurn) {
            if (bonusReady) observer.refresh(false);
            String next = game.getCurrentPlayer().getName();
            screen.setMessage(message.isEmpty() ? "Turn passes to " + next + "." : message);
            screen.waitForPresentation(1_000, () -> {
                if (stopped)
                    return;
                if (!bonusReady) observer.refresh(false);
                screen.sound(Sound.TURN);
                screen.announceTurn(game.getCurrentPlayer());
                completeTurnPresentation("Roll the dice.");
            });
        } else {
            observer.refresh(false);
            completeTurnPresentation(message);
        }
    }

    private void completeTurnPresentation(String message) {
        PendingExtraRoll pendingRoll = game.getPendingExtraRoll();
        if (pendingRoll == PendingExtraRoll.SURPRISE) {
            screen.sound(Sound.EXTRA_TURN);
            screen.notifyPlayer("Bonus roll!", GOLD);
            message = bonusRollInstruction();
        } else if (pendingRoll == PendingExtraRoll.SIX) {
            screen.sound(Sound.EXTRA_TURN);
            screen.notifyPlayer("Extra turn!", GOLD);
            if (message.isEmpty())
                message = game.getCurrentPlayer().getName() + " can roll again.";
        }
        screen.setMessage(message);
        busy = false;
        Player player = game.getDecisionPlayer();
        if (!player.isComputer()) {
            screen.setRollEnabled(!game.isOver() && !game.isMovePending());
            return;
        }

        // Use the board timeline so leave confirmation pauses decisions and disposal cancels them.
        lockInput();
        screen.setMessage(player.getName() + (game.isMovePending() ? " is choosing a piece." : " is rolling."));
        screen.waitForPresentation(screen.scaled(480), () -> {
            if (stopped || game.isOver()) return;
            busy = false;
            if (game.isMovePending()) performMove(strategy.choosePiece(game));
            else performRoll();
        });
    }

    private String bonusRollInstruction() {
        return game.getCurrentPlayer().getName() + ", roll the Regular and UltraBoost dice for your bonus roll.";
    }

    private void lockInput() {
        busy = true;
        screen.setRollEnabled(false);
        screen.setHighlights(List.of());
        screen.setLegalPaths(Map.of());
    }

}
