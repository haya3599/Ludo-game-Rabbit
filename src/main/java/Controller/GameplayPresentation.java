package Controller;

import Model.Game;
import Model.GameplayEvent;
import View.AudioManager.Sound;
import View.GameScreen;
import View.GameScreen.SquareEffect;

import java.awt.Color;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static View.GameScreen.SquareEffect.*;

/** Plays a resolved action in order, without advancing a turn or saving a result. */
record GameplayPresentation(Game game, GameScreen screen, BooleanSupplier stopped,
                            Consumer<GameplayEvent.Cue> royalEvent) {
    private static final Color GOLD = new Color(246, 183, 50);
    private static final Color GREEN = new Color(100, 232, 154);
    private static final Color RED = new Color(237, 101, 113);

    void play(List<GameplayEvent> events, Runnable completion) {
        presentEvents(events, 0, completion);
    }

    private void presentEvents(List<GameplayEvent> events, int start, Runnable completion) {
        if (stopped.getAsBoolean())
            return;
        for (int index = start; index < events.size(); index++) {
            int next = index + 1;
            GameplayEvent event = events.get(index);
            if (event instanceof GameplayEvent.Motion motion) {
                if (motion.travel() == GameplayEvent.Travel.CAPTURE) {
                    screen.sound(Sound.CAPTURE);
                    screen.flashSquare(motion.path().get(0), GOLD, SPARKS, 710);
                    screen.notifyPlayer("Piece captured!", GOLD);
                }
                screen.playMotion(motion, square -> {
                    screen.sound(Sound.STEP);
                    screen.flashSquare(square, GOLD, RING, 290);
                }, () -> presentEvents(events, next, completion));
                return;
            }
            if (event instanceof GameplayEvent.Cue cue) {
                int hold = presentCue(cue);
                if (hold > 0 && screen.motionEnabled()) {
                    screen.waitForPresentation(screen.scaled(hold), () -> presentEvents(events, next, completion));
                    return;
                }
            }
        }
        completion.run();
    }

    private int presentCue(GameplayEvent.Cue cue) {
        return switch (cue.type()) {
            case CASTLE_EXIT -> showCue(cue, Sound.CASTLE_EXIT, GOLD, SPARKS, 390, 0);
            case LANDING -> showCue(cue, Sound.LAND, GOLD, RING, 550, 0);
            case BLOCK_CREATED -> showCue(cue, Sound.BLOCK_CREATE, GOLD, SHIELD, 680, 0);
            case BLOCK_REMOVED -> showCue(cue, Sound.BLOCK_BREAK, GOLD, RING, 470, 0);
            case PROTECTED -> showCue(cue, Sound.PROTECT, GOLD, SHIELD, 820, 0);
            case QUESTION -> showCue(cue, Sound.QUESTION, GOLD, RING, 820, 230);
            case CORRECT -> showCue(cue, Sound.CORRECT, GREEN, SPARKS, 780, 150);
            case INCORRECT -> showCue(cue, Sound.INCORRECT, RED, RING, 750, 150);
            case SURPRISE_POSITIVE -> {
                screen.sound(Sound.SURPRISE);
                yield showCue(cue, Sound.BENEFIT, GREEN, SPARKS, 950, 210);
            }
            case SURPRISE_NEGATIVE -> {
                screen.sound(Sound.SURPRISE);
                yield showCue(cue, Sound.PENALTY, RED, SPARKS, 950, 210);
            }
            case HOME_ENTRY -> showCue(cue, Sound.HOME_ENTRY, GOLD, RING, 640, 0);
            case FINAL_HOME -> {
                screen.notifyAchievement(cue.message(), GOLD);
                yield showCue(cue, Sound.HOME, GOLD, SPARKS, 1_250, 0);
            }
            case VICTORY -> {
                screen.notifyAchievement(cue.message(), GOLD);
                screen.flashSquare(cue.square(), GOLD, SPARKS, 1_450);
                screen.flashSquare(cue.square(), GOLD, CROWN, 1_450);
                if (!game.isOver())
                    screen.sound(Sound.VICTORY);
                yield 0;
            }
        };
    }

    private int showCue(
            GameplayEvent.Cue cue, Sound sound, Color color, SquareEffect effect, int duration, int hold) {
        screen.sound(sound);
        if (cue.royalOutcome() != null) royalEvent.accept(cue);
        screen.flashSquare(cue.square(), color, effect, duration);
        screen.notifyPlayer(cue.message(), color);
        return hold;
    }
}
