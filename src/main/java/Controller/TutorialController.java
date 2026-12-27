package Controller;

import Model.Game;
import Model.Piece;
import Model.TutorialPreferences;
import Model.TutorialSession;
import Model.TutorialSession.Phase;
import View.AudioManager;
import View.AudioManager.Sound;
import View.EffectSettings;
import View.GameScreen;
import View.TutorialMilestone;
import View.TutorialScreen;

import javax.swing.JComponent;
import java.util.function.Consumer;

/** Owns one practice run on the EDT. No history store or real match is attached. */
final class TutorialController {
    private final EffectSettings settings;
    private final AudioManager audio;
    private final Consumer<JComponent> display;
    private final Consumer<ScreenId> navigate;
    private TutorialSession session;
    private TutorialScreen view;
    private TutorialMilestone milestone;
    private GameplayPresentation presentation;

    TutorialController(EffectSettings settings, AudioManager audio,
                       Consumer<JComponent> display, Consumer<ScreenId> navigate) {
        this.settings = settings;
        this.audio = audio;
        this.display = display;
        this.navigate = navigate;
    }

    void welcome(TutorialPreferences preferences) {
        if (!preferences.firstLaunch()) return;
        showMilestone(TutorialMilestone.welcome(settings, () -> {
            preferences.remember(TutorialPreferences.Decision.START);
            start();
        }, () -> {
            preferences.remember(TutorialPreferences.Decision.SKIP);
            leave(ScreenId.SETUP);
        }));
    }

    private void showMilestone(TutorialMilestone screen) {
        milestone = screen;
        display.accept(screen);
        screen.start(settings.get().speed());
    }

    void start() {
        close();
        session = new TutorialSession();
        openBoard();
    }

    private void openBoard() {
        if (view != null) view.stop();
        Game game = session.game();
        TutorialScreen next = new TutorialScreen(game, settings, audio,
                this::start, () -> leave(ScreenId.SETUP), () -> leave(ScreenId.HOME));
        view = next;
        next.onInput(this::roll, this::choose, this::answer);
        presentation = new GameplayPresentation(game, next.match(), () -> view != next, next::outcome);
        display.accept(next);
        next.match().startMatchPresentation(false);
        next.display(session);
    }

    private void roll() {
        if (session == null || !session.roll()) return;
        TutorialScreen current = view;
        Game game = session.game();
        GameScreen match = current.match();
        current.display(session);
        match.sound(Sound.DICE_ROLL);
        match.playRoll(game.getLastDiceRoll(), game.getLastMultiplierDieName(), () -> {
            if (current != view) return;
            match.sound(Sound.DICE_SETTLE);
            if (game.getLastRoll() == 6) match.sound(Sound.SIX);
            if (!game.isMovePending()) match.sound(Sound.NO_MOVE);
            presented(Phase.ROLLING);
        });
    }

    private void choose(Piece piece) {
        if (session == null || session.phase() != Phase.SELECT) return;
        if (piece != session.target()) {
            view.nudge();
            return;
        }
        GameScreen match = view.match();
        match.beginMovement();
        if (!session.select(piece)) {
            match.endMovement();
            view.nudge();
            return;
        }
        match.sound(Sound.SELECT);
        presentMovement(Phase.MOVING);
    }

    private void answer(int choice) {
        if (session == null || session.phase() != Phase.ANSWER) return;
        view.match().beginMovement();
        if (!session.answer(choice)) {
            view.match().endMovement();
            view.nudge();
            return;
        }
        presentMovement(Phase.RESOLVING);
    }

    private void presentMovement(Phase animation) {
        TutorialScreen current = view;
        current.display(session);
        presentation.play(session.game().getActionEvents(), () -> {
            if (current != view) return;
            current.match().endMovement();
            presented(animation);
        });
    }

    private void presented(Phase animation) {
        session.presented(animation);
        view.display(session);
        if (session.phase() != Phase.FEEDBACK) return;
        TutorialScreen current = view;
        Game game = session.game();
        int hold = game.isOver() ? 2400 : 1650;
        current.match().waitForPresentation(hold, () -> {
            if (current != view || session.phase() != Phase.FEEDBACK) return;
            session.presented(Phase.FEEDBACK);
            if (session.phase() == Phase.COMPLETE) {
                celebrate();
            } else if (session.game() != game) {
                openBoard();
            } else {
                current.match().sound(game.isExtraRollReady() ? Sound.EXTRA_TURN : Sound.TURN);
                current.display(session);
            }
        });
    }

    private void celebrate() {
        close();
        showMilestone(TutorialMilestone.victory(settings, () -> leave(ScreenId.SETUP),
                this::start, () -> leave(ScreenId.HOME)));
        if (audio != null) {
            audio.startMatch();
            audio.finishMatch();
        }
    }

    private void leave(ScreenId destination) {
        close();
        navigate.accept(destination);
    }

    void close() {
        if (session != null) session.close();
        if (view != null) view.stop();
        if (milestone != null) {
            milestone.stop();
            if (audio != null) audio.leaveMatch();
        }
        session = null;
        view = null;
        milestone = null;
        presentation = null;
    }
}
