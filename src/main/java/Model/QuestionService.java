package Model;

import Model.AdminService.Session;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** The authenticated catalog, including editing and spreadsheet export. */
public final class QuestionService {
    private final AdminService administrators;
    private final LudoDatabase database;

    public QuestionService(AdminService administrators) {
        this.administrators = administrators;
        this.database = administrators.database();
    }

    public Catalog catalog(Session session, String search, Difficulty difficulty) {
        String term = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
        return database.read(connection -> {
            administrators.requireRole(connection, session, Role.ADMIN);
            Map<Difficulty, Integer> counts = new EnumMap<>(Difficulty.class);
            for (Difficulty level : Difficulty.values()) {
                counts.put(level, 0);
            }
            List<Entry> matches = new ArrayList<>();
            for (Entry entry : readQuestions(connection)) {
                Question question = entry.question();
                counts.merge(question.getDifficulty(), 1, Integer::sum);
                if ((difficulty == null || difficulty == question.getDifficulty())
                        && (contains(question.getPrompt(), term)
                        || question.getChoices().stream().anyMatch(choice -> contains(choice, term)))) {
                    matches.add(entry);
                }
            }
            return new Catalog(List.copyOf(matches), Map.copyOf(counts));
        });
    }

    public long add(Session session, Question question) {
        return database.write(connection -> {
            administrators.requireRole(connection, session, Role.ADMIN);
            try (var statement = connection.prepareStatement(QuestionBank.INSERT + " RETURNING id")) {
                QuestionBank.bind(statement, Objects.requireNonNull(question, "Question is required."));
                try (var row = statement.executeQuery()) {
                    row.next();
                    return row.getLong(1);
                }
            }
        });
    }

    public void update(Session session, long id, Question question) {
        database.write(connection -> {
            administrators.requireRole(connection, session, Role.ADMIN);
            try (var statement = connection.prepareStatement("""
                    UPDATE questions SET difficulty = ?, prompt = ?, choice_a = ?, choice_b = ?,
                                         choice_c = ?, choice_d = ?, correct_choice = ? WHERE id = ?
                    """)) {
                QuestionBank.bind(statement, Objects.requireNonNull(question, "Question is required."));
                statement.setLong(8, id);
                requireExisting(statement.executeUpdate());
            }
            return null;
        });
    }

    public void delete(Session session, long id) {
        database.write(connection -> {
            administrators.requireRole(connection, session, Role.ADMIN);
            try (var statement = connection.prepareStatement("DELETE FROM questions WHERE id = ?")) {
                statement.setLong(1, id);
                requireExisting(statement.executeUpdate());
            }
            return null;
        });
    }

    public void exportTsv(Session session, Path destination, boolean replaceExisting) throws IOException {
        List<Entry> entries = database.read(connection -> {
            administrators.requireRole(connection, session, Role.ADMIN);
            return readQuestions(connection);
        });
        Path target = destination.toAbsolutePath().normalize();
        Path file = database.file();
        for (String suffix : List.of("", "-journal", "-wal", "-shm")) {
            Path protectedFile = file.resolveSibling(file.getFileName() + suffix);
            if (target.equals(protectedFile) || Files.exists(target) && Files.exists(protectedFile)
                    && Files.isSameFile(target, protectedFile)) {
                throw new IOException("Choose a destination outside the database files.");
            }
        }
        Path temporary = Files.createTempFile(target.getParent(), ".ludo-questions-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                writer.write("\uFEFFDifficulty\tCorrect choice (0-3)\tQuestion\tChoice A\tChoice B\tChoice C\tChoice D\r\n");
                for (Entry entry : entries) {
                    Question question = entry.question();
                    writer.write(question.getDifficulty().name());
                    writer.write("\t" + question.getCorrectChoice() + "\t" + cell(question.getPrompt()));
                    for (String choice : question.getChoices()) {
                        writer.write("\t" + cell(choice));
                    }
                    writer.write("\r\n");
                }
            }
            if (replaceExisting) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(temporary, target);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static List<Entry> readQuestions(Connection connection) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT id, " + QuestionBank.FIELDS + " FROM questions ORDER BY id");
             var rows = statement.executeQuery()) {
            List<Entry> entries = new ArrayList<>();
            while (rows.next()) {
                entries.add(new Entry(rows.getLong("id"), QuestionBank.question(rows)));
            }
            return entries;
        }
    }

    private static boolean contains(String text, String term) {
        return text.toLowerCase(Locale.ROOT).contains(term);
    }

    private static void requireExisting(int changed) {
        if (changed == 0) {
            throw new IllegalArgumentException("That question no longer exists.");
        }
    }

    private static String cell(String value) {
        // Excel can interpret author-provided text as a formula when it opens a TSV.
        String trimmed = value.stripLeading();
        if ("\t\r\n".indexOf(value.charAt(0)) >= 0
                || !trimmed.isEmpty() && "=+-@＝＋－＠\uFEFF".indexOf(trimmed.charAt(0)) >= 0) {
            value = "'" + value;
        }
        if (value.indexOf('"') >= 0 || value.indexOf('\t') >= 0 || value.indexOf('\r') >= 0
                || value.indexOf('\n') >= 0) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }

    public record Entry(long id, Question question) {}

    public record Catalog(List<Entry> questions, Map<Difficulty, Integer> counts) {}
}
