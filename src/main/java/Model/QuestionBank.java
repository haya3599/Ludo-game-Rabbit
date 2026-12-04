package Model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

final class QuestionBank {

    private static final Map<Difficulty, List<Question>> QUESTIONS = loadQuestions();

    private QuestionBank() { }

    static Question pick(Difficulty difficulty, Random random) {
        List<Question> questions = QUESTIONS.get(difficulty);
        return questions.get(random.nextInt(questions.size()));
    }

    private static Map<Difficulty, List<Question>> loadQuestions() {
        Map<Difficulty, List<Question>> byDifficulty = new EnumMap<>(Difficulty.class);
        try (var input = Objects.requireNonNull(QuestionBank.class.getResourceAsStream("/questions.tsv"),
                "Missing questions.tsv in the application resources.");
             var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] fields = line.split("\t", -1);
                if (fields.length != 7) {
                    throw new IllegalArgumentException("Invalid question row: " + line);
                }
                Difficulty difficulty = Difficulty.valueOf(fields[0]);
                Question question = new Question(difficulty, fields[2],
                        List.of(fields[3], fields[4], fields[5], fields[6]), Integer.parseInt(fields[1]));
                byDifficulty.computeIfAbsent(difficulty, ignored -> new ArrayList<>()).add(question);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not load the question bank.", exception);
        }
        for (Difficulty difficulty : Difficulty.values()) {
            if (!byDifficulty.containsKey(difficulty)) {
                throw new IllegalStateException("Missing questions for " + difficulty.getDisplayName());
            }
            byDifficulty.put(difficulty, List.copyOf(byDifficulty.get(difficulty)));
        }
        return Map.copyOf(byDifficulty);
    }
}
