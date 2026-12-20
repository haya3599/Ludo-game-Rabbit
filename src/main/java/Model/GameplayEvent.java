package Model;

import java.util.List;

/** Ordered facts about an accepted action, recorded as the model resolves it. */
public sealed interface GameplayEvent permits GameplayEvent.Motion, GameplayEvent.Cue {
    enum Travel { ROUTE, TELEPORT, CAPTURE }

    record Motion(Piece piece, Travel travel, List<GridPoint> path) implements GameplayEvent {
        public Motion {
            path = List.copyOf(path);
        }
    }

    enum Type {
        CASTLE_EXIT, LANDING, BLOCK_CREATED, BLOCK_REMOVED, PROTECTED, QUESTION,
        CORRECT, INCORRECT, SURPRISE_POSITIVE, SURPRISE_NEGATIVE, HOME_ENTRY, FINAL_HOME, VICTORY
    }

    record Cue(Type type, GridPoint square, String message, RoyalOutcome royalOutcome,
               Player affectedPlayer) implements GameplayEvent {
        public Cue(Type type, GridPoint square, String message) {
            this(type, square, message, null, null);
        }

        public Cue(Type type, GridPoint square, String message, RoyalOutcome royalOutcome) {
            this(type, square, message, royalOutcome, null);
        }
    }
}
