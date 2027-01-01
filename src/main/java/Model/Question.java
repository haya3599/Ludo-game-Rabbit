package Model;

import java.util.List;

/** A course question with four answer choices. */
public final class Question {

    private final Difficulty difficulty;
    private final String prompt;
    private final List<String> choices;
    private final int correctChoice;

    public Question(Difficulty difficulty, String prompt, List<String> choices, int correctChoice) {
        if (difficulty == null || prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Enter a question and select its difficulty.");
        }
        if (choices == null || choices.size() != 4
                || choices.stream().anyMatch(choice -> choice == null || choice.isBlank())
                || choices.stream().map(String::strip).distinct().count() != 4) {
            throw new IllegalArgumentException("Enter four distinct answer choices.");
        }
        if (correctChoice < 0 || correctChoice >= 4) {
            throw new IllegalArgumentException("Select the correct answer.");
        }
        this.difficulty = difficulty;
        this.prompt = prompt;
        this.choices = List.copyOf(choices);
        this.correctChoice = correctChoice;
    }

    public Difficulty getDifficulty() { return difficulty; }

    public String getPrompt() { return prompt; }

    public List<String> getChoices() { return choices; }
    public int getCorrectChoice() { return correctChoice; }

    int steps() {
        return switch (difficulty) {
            case EASY -> 1;
            case MEDIUM -> 2;
            case HARD -> 3;
        };
    }

    boolean isCorrect(int choice) { return choice == correctChoice; }
}
