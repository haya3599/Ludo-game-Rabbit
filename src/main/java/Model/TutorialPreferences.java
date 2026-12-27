package Model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** A per-user first-run decision, independent of the question bank and history. */
public final class TutorialPreferences {
    public enum Decision { START, SKIP }

    private final Path file;
    private boolean decided;

    public TutorialPreferences(Path file) {
        this.file = file.toAbsolutePath();
        try {
            decided = Files.isRegularFile(file);
        } catch (SecurityException ignored) {
            // A read-only profile can still play.
        }
    }

    public static TutorialPreferences local() {
        return new TutorialPreferences(Path.of(System.getProperty("user.home"), ".ludo-royal", "onboarding.txt"));
    }

    public boolean firstLaunch() {
        return !decided;
    }

    public void remember(Decision choice) {
        if (decided) return;
        decided = true;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, choice.name(), StandardOpenOption.CREATE_NEW);
        } catch (IOException | SecurityException ignored) {
            // Keep the choice for this process if the profile cannot be written.
        }
    }
}
