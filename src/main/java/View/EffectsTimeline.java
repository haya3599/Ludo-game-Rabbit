package View;

import javax.swing.Timer;
import java.util.function.DoubleConsumer;

/** One cancellable Swing animation at a time. All calls are on the EDT. */
final class EffectsTimeline {
    private final Timer timer = new Timer(16, event -> tick());
    private long started;
    private long duration;
    private long pausedAt;
    private DoubleConsumer frame;
    private Runnable completion;

    void play(int milliseconds, DoubleConsumer frame, Runnable completion) {
        cancel();
        if (milliseconds <= 0) {
            frame.accept(1.0);
            completion.run();
            return;
        }
        this.frame = frame;
        this.completion = completion;
        started = System.nanoTime();
        duration = milliseconds * 1_000_000L;
        frame.accept(0);
        timer.start();
    }

    private void tick() {
        if (frame == null || pausedAt != 0) return;
        double progress = Math.min(1, (System.nanoTime() - started) / (double) duration);
        if (progress == 1) finish();
        else frame.accept(progress);
    }

    void finish() {
        if (frame == null) return;
        DoubleConsumer finalFrame = frame;
        Runnable done = completion;
        cancel();
        finalFrame.accept(1);
        done.run();
    }

    void pause() {
        if (frame == null || pausedAt != 0) return;
        pausedAt = System.nanoTime();
        timer.stop();
    }

    void resume() {
        if (pausedAt == 0) return;
        started += System.nanoTime() - pausedAt;
        pausedAt = 0;
        timer.start();
    }

    void cancel() {
        timer.stop();
        pausedAt = 0;
        frame = null;
        completion = null;
    }
}
