package Model;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/** A completed game's result in finishing order. */
public record GameHistoryEntry(long gameId, Difficulty difficulty, LocalDateTime timestamp,
                               List<String> rankings, long durationSeconds) {
    public GameHistoryEntry {
        Objects.requireNonNull(difficulty, "difficulty");
        timestamp = Objects.requireNonNull(timestamp, "timestamp").truncatedTo(ChronoUnit.SECONDS);
        rankings = List.copyOf(rankings);
        if (gameId <= 0 || durationSeconds < 0 || timestamp.getYear() < 1 || timestamp.getYear() > 9999
                || rankings.size() < 2 || rankings.size() > 4 || rankings.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("Invalid completed game result.");
        }
    }
}
