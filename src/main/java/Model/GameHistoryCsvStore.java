package Model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.DateTimeException;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/** Reads and writes completed games in the official history CSV format. */
public final class GameHistoryCsvStore {
    private static final String HEADER = "gameID,difficulty,timestamp(DD/MM/YYYY; HH:MM:SS),"
            + "1st_place_name,2nd_place_name,3rd_place_name,4rd_place_name,game_duration(HH:MM:SS)";
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter
            .ofPattern("dd/MM/uuuu;HH:mm:ss", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern FIELD = Pattern.compile("\"((?:[^\"]++|\"\")*+)\"|([^\",\\r\\n]*)");
    private static final Pattern DURATION = Pattern.compile("([0-9]{2,}):([0-5][0-9]):([0-5][0-9])");
    private static final Object WRITE_LOCK = new Object();
    private final Path file;
    private final Set<CompletableFuture<Void>> pendingSaves = new HashSet<>();

    public GameHistoryCsvStore(Path file) {
        this.file = file.toAbsolutePath().normalize();
    }

    /** Registers an attempt before it starts. Run the returned callback when it finishes. */
    public Runnable registerPendingSave() {
        var completion = new CompletableFuture<Void>();
        synchronized (pendingSaves) {
            pendingSaves.add(completion);
        }
        return () -> {
            completion.complete(null);
            synchronized (pendingSaves) {
                pendingSaves.remove(completion);
            }
        };
    }

    /** Returns a snapshot of the attempts to wait for, including failed attempts. */
    public CompletableFuture<Void> pendingSavesAtOpen() {
        synchronized (pendingSaves) {
            return CompletableFuture.allOf(pendingSaves.toArray(CompletableFuture<?>[]::new));
        }
    }

    public List<GameHistoryEntry> load() throws IOException {
        String csv;
        try {
            csv = Files.readString(file);
        } catch (NoSuchFileException exception) {
            return List.of();
        }
        if (csv.startsWith("\uFEFF")) {
            csv = csv.substring(1);
        }
        int headerEnd = csv.indexOf('\n');
        String header = headerEnd < 0 ? csv : csv.substring(0, headerEnd);
        if (header.endsWith("\r")) {
            header = header.substring(0, header.length() - 1);
        }
        if (!HEADER.equals(header)) {
            throw new IOException("Game history CSV has an unexpected header.");
        }
        List<GameHistoryEntry> entries = new ArrayList<>();
        var ids = new HashSet<Long>();
        var field = FIELD.matcher(csv);
        int position = headerEnd < 0 ? csv.length() : headerEnd + 1;
        while (position < csv.length()) {
            List<String> values = new ArrayList<>(8);
            for (int column = 0; column < 8; column++) {
                if (!field.region(position, csv.length()).lookingAt()) {
                    throw invalidRow(entries.size(), null);
                }
                values.add(field.group(1) == null ? field.group(2) : field.group(1).replace("\"\"", "\""));
                position = field.end();
                if (column < 7) {
                    if (position == csv.length() || csv.charAt(position++) != ',') {
                        throw invalidRow(entries.size(), null);
                    }
                }
            }
            if (csv.startsWith("\r\n", position)) {
                position += 2;
            } else if (csv.startsWith("\n", position)) {
                position++;
            } else if (position < csv.length()) {
                throw invalidRow(entries.size(), null);
            }
            GameHistoryEntry entry;
            try {
                entry = parse(values);
            } catch (IllegalArgumentException | DateTimeException | ArithmeticException exception) {
                throw invalidRow(entries.size(), exception);
            }
            if (!ids.add(entry.gameId())) {
                throw invalidRow(entries.size(), null);
            }
            entries.add(entry);
        }
        return List.copyOf(entries);
    }

    public void save(GameHistoryEntry entry) throws IOException {
        Objects.requireNonNull(entry, "entry");
        synchronized (WRITE_LOCK) {
            List<GameHistoryEntry> existing = load();
            for (GameHistoryEntry saved : existing) {
                if (saved.gameId() == entry.gameId()) {
                    if (saved.equals(entry)) {
                        return;
                    }
                    throw new IOException("Game history ID already has a different result: " + entry.gameId());
                }
            }
            writeWithNewEntry(existing, entry);
        }
    }

    public void saveCompletedGame(Difficulty difficulty, LocalDateTime timestamp,
                                  List<String> rankings, long durationSeconds) throws IOException {
        synchronized (WRITE_LOCK) {
            List<GameHistoryEntry> existing = load();
            long lastId = existing.stream().mapToLong(GameHistoryEntry::gameId).max().orElse(0);
            if (lastId == Long.MAX_VALUE) {
                throw new IOException("No more game history IDs are available.");
            }
            var entry = new GameHistoryEntry(lastId + 1, difficulty, timestamp, rankings, durationSeconds);
            writeWithNewEntry(existing, entry);
        }
    }

    private void writeWithNewEntry(List<GameHistoryEntry> existing, GameHistoryEntry entry) throws IOException {
        var csv = new StringBuilder(HEADER).append('\n');
        existing.forEach(saved -> append(csv, saved));
        append(csv, entry);
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "game-history-", ".tmp");
        try {
            Files.writeString(temporary, csv);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static GameHistoryEntry parse(List<String> fields) {
        List<String> rankings = new ArrayList<>(fields.subList(3, 7));
        while (!rankings.isEmpty() && rankings.get(rankings.size() - 1).isEmpty()) {
            rankings.remove(rankings.size() - 1);
        }
        var duration = DURATION.matcher(fields.get(7));
        if (!duration.matches()) {
            throw new IllegalArgumentException("Invalid game duration.");
        }
        long hours = Math.multiplyExact(Long.parseLong(duration.group(1)), 3600);
        long seconds = Math.addExact(hours, Long.parseLong(duration.group(2)) * 60
                + Long.parseLong(duration.group(3)));
        return new GameHistoryEntry(Long.parseLong(fields.get(0)),
                Difficulty.valueOf(fields.get(1).toUpperCase(Locale.ROOT)),
                LocalDateTime.parse(fields.get(2).strip(), TIMESTAMP), rankings, seconds);
    }

    private static IOException invalidRow(int previousEntries, Exception cause) {
        return new IOException("Invalid game history CSV record " + (previousEntries + 2) + ".", cause);
    }

    private static void append(StringBuilder csv, GameHistoryEntry entry) {
        csv.append(entry.gameId()).append(',')
                .append(entry.difficulty().name().toLowerCase(Locale.ROOT)).append(',')
                .append(TIMESTAMP.format(entry.timestamp())).append(',');
        for (int place = 0; place < 4; place++) {
            if (place < entry.rankings().size()) {
                String name = entry.rankings().get(place);
                if (name.indexOf(',') >= 0 || name.indexOf('"') >= 0
                        || name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {
                    csv.append('"').append(name.replace("\"", "\"\"")).append('"');
                } else {
                    csv.append(name);
                }
            }
            csv.append(',');
        }
        long seconds = entry.durationSeconds();
        csv.append(String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60))
                .append('\n');
    }
}
