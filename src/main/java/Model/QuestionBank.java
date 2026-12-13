package Model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Reads the current questions from the same store used by management. */
final class QuestionBank {
    static final String FIELDS = "difficulty, prompt, choice_a, choice_b, choice_c, choice_d, correct_choice";
    static final String INSERT = "INSERT INTO questions (" + FIELDS + ") VALUES (?, ?, ?, ?, ?, ?, ?)";
    private static final String SEED_VERSION_PREFIX = "# Seed version ";
    private QuestionBank() {}

    static Question pick(Difficulty difficulty, Random random) {
        return pick(LudoDatabase.local(), difficulty, random);
    }

    static Question pick(LudoDatabase database, Difficulty difficulty, Random random) {
        return database.read(connection -> {
            List<Question> questions = new ArrayList<>();
            try (var statement = connection.prepareStatement(
                    "SELECT " + FIELDS + " FROM questions WHERE difficulty = ? ORDER BY id")) {
                statement.setString(1, difficulty.name());
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        questions.add(question(rows));
                    }
                }
            }
            return questions.isEmpty() ? null : questions.get(random.nextInt(questions.size()));
        });
    }

    static Question question(ResultSet row) throws SQLException {
        return new Question(Difficulty.valueOf(row.getString("difficulty")), row.getString("prompt"),
                List.of(row.getString("choice_a"), row.getString("choice_b"),
                        row.getString("choice_c"), row.getString("choice_d")), row.getInt("correct_choice"));
    }

    static void bind(PreparedStatement statement, Question question) throws SQLException {
        statement.setString(1, question.getDifficulty().name());
        statement.setString(2, question.getPrompt());
        for (int choice = 0; choice < 4; choice++) {
            statement.setString(3 + choice, question.getChoices().get(choice));
        }
        statement.setInt(7, question.getCorrectChoice());
    }

    static void importSeed(Connection connection, int installedVersion) throws SQLException {
        var input = QuestionBank.class.getResourceAsStream("/questions.tsv");
        if (input == null) {
            throw new LudoDatabase.StorageException("The bundled question bank is missing.", null);
        }
        try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
             var insert = connection.prepareStatement(INSERT)) {
            int lineNumber = 0;
            int seedVersion = 1;
            for (String line; (line = reader.readLine()) != null;) {
                lineNumber++;
                try {
                    if (line.startsWith(SEED_VERSION_PREFIX)) {
                        seedVersion = Integer.parseInt(line.substring(SEED_VERSION_PREFIX.length()));
                    }
                    if (line.isBlank() || line.startsWith("#") || seedVersion <= installedVersion) {
                        continue;
                    }
                    String[] fields = line.split("\\t", -1);
                    if (fields.length != 7) {
                        throw new IllegalArgumentException("Expected seven tab-separated fields.");
                    }
                    bind(insert, new Question(Difficulty.valueOf(fields[0]), fields[2],
                            List.of(fields[3], fields[4], fields[5], fields[6]), Integer.parseInt(fields[1])));
                    insert.addBatch();
                } catch (IllegalArgumentException exception) {
                    throw new LudoDatabase.StorageException("Invalid bundled question at line " + lineNumber + ".",
                            exception);
                }
            }
            insert.executeBatch();
        } catch (IOException exception) {
            throw new LudoDatabase.StorageException("Could not read the bundled question bank.", exception);
        }
    }
}
