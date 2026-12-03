package Model;

import java.util.List;

/** A course question with four answer choices. */
public final class Question {

    private final Difficulty difficulty;
    private final String prompt;
    private final List<String> choices;
    private final int correctChoice;

    Question(Difficulty difficulty, String prompt, List<String> choices, int correctChoice) {
        this.difficulty = difficulty;
        this.prompt = prompt;
        this.choices = List.copyOf(choices);
        this.correctChoice = correctChoice;
        if (prompt.isBlank() || this.choices.size() != 4 || this.choices.stream().anyMatch(String::isBlank)
                || this.choices.stream().distinct().count() != 4 || correctChoice < 0 || correctChoice >= 4) {
            throw new IllegalArgumentException("A question requires a prompt and four distinct choices.");
        }
    }

    public Difficulty getDifficulty() { return difficulty; }

    public String getPrompt() { return prompt; }

    public List<String> getChoices() { return choices; }

    int steps() {
        return switch (difficulty) {
            case EASY -> 1;
            case MEDIUM -> 2;
            case HARD -> 3;
        };
    }

    boolean isCorrect(int choice) { return choice == correctChoice; }
}
