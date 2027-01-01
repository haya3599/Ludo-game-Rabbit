package Model;

import Model.AdminService.AccessDenied;
import Model.AdminService.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class QuestionServiceTest {
    private static final String EMAIL = "owner@example.test";
    private static final String PASSWORD = "A long owner passphrase";
    private static final List<String> CHOICES = List.of("Mercury", "Venus", "Earth", "Mars");

    @TempDir Path directory;
    private LudoDatabase database;
    private QuestionService questions;
    private Session session;

    @BeforeEach
    void openDatabase() {
        database = LudoDatabase.openWithoutDemo(directory.resolve("question bank #1.sqlite3"));
        AdminService administrators = new AdminService(database, true);
        session = administrators.createInitialSuperAdmin("Owner", EMAIL, PASSWORD.toCharArray());
        questions = new QuestionService(administrators);
    }

    @Test
    void preservesEverySeedFieldAndNeverReimportsDeletedQuestions() throws Exception {
        List<String> seed;
        try (var reader = new BufferedReader(new InputStreamReader(
                getClass().getResourceAsStream("/questions.tsv"), StandardCharsets.UTF_8))) {
            seed = reader.lines().filter(line -> !line.isBlank() && !line.startsWith("#")).toList();
        }
        var original = questions.catalog(session, "", null);
        assertEquals(seed.size(), original.questions().size());
        assertEquals(Map.of(Difficulty.EASY, 13, Difficulty.MEDIUM, 13, Difficulty.HARD, 14), original.counts());
        for (int index = 0; index < seed.size(); index++) {
            Question question = original.questions().get(index).question();
            assertEquals(seed.get(index), String.join("\t", question.getDifficulty().name(),
                    Integer.toString(question.getCorrectChoice()), question.getPrompt(),
                    String.join("\t", question.getChoices())));
            questions.delete(session, original.questions().get(index).id());
        }

        var reopened = reopen().catalog(session, "", null);
        assertTrue(reopened.questions().isEmpty());
        assertEquals(Map.of(Difficulty.EASY, 0, Difficulty.MEDIUM, 0, Difficulty.HARD, 0), reopened.counts());
    }

    @Test
    void upgradesVersionOneWithoutRestoringDeletedQuestionsOrReplacingEdits() {
        database.write(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM questions WHERE id > 30");
                statement.executeUpdate("PRAGMA user_version = 1");
            }
            return null;
        });
        questions.delete(session, 1);
        questions.update(session, 2, new Question(Difficulty.EASY, "Edited before upgrade", CHOICES, 0));
        long customId = questions.add(session, new Question(Difficulty.MEDIUM, "Added before upgrade", CHOICES, 1));

        for (int launch = 0; launch < 2; launch++) {
            var catalog = reopen().catalog(session, "", null);
            assertEquals(40, catalog.questions().size());
            assertTrue(catalog.questions().stream().noneMatch(entry -> entry.id() == 1));
            assertTrue(catalog.questions().stream().anyMatch(entry -> entry.id() == 2
                    && entry.question().getPrompt().equals("Edited before upgrade")));
            assertTrue(catalog.questions().stream().anyMatch(entry -> entry.id() == customId
                    && entry.question().getPrompt().equals("Added before upgrade")));
        }
    }

    @Test
    void persistsCreateUpdateDeleteAndFiltersSearchAndCounts() {
        long id = questions.add(session, new Question(Difficulty.EASY, "Which planet?", CHOICES, 1));
        QuestionService reopened = reopen();
        var easy = reopened.catalog(session, " PLANET ", Difficulty.EASY);
        assertEquals(id, easy.questions().get(0).id());
        assertEquals(14, easy.counts().get(Difficulty.EASY));
        assertTrue(reopened.catalog(session, "Which planet?", Difficulty.HARD).questions().isEmpty());

        reopened.update(session, id, new Question(Difficulty.HARD, "Which red planet?", CHOICES, 3));
        var hard = reopen().catalog(session, "mArS", Difficulty.HARD);
        assertEquals(1, hard.questions().size());
        assertEquals("Which red planet?", hard.questions().get(0).question().getPrompt());
        assertEquals(3, hard.questions().get(0).question().getCorrectChoice());
        assertEquals(Map.of(Difficulty.EASY, 13, Difficulty.MEDIUM, 13, Difficulty.HARD, 15), hard.counts());

        questions = reopen();
        questions.delete(session, id);
        assertThrows(IllegalArgumentException.class, () -> questions.delete(session, id));
        assertThrows(IllegalArgumentException.class, () -> questions.update(session, id,
                new Question(Difficulty.EASY, "Missing row", CHOICES, 0)));
        assertTrue(reopen().catalog(session, "Which red planet?", null).questions().isEmpty());
    }

    @Test
    void validatesQuestionsAndRejectsPlayerMutations() {
        assertThrows(IllegalArgumentException.class, () -> new Question(null, "Prompt", CHOICES, 0));
        assertThrows(IllegalArgumentException.class, () -> new Question(Difficulty.EASY, " ", CHOICES, 0));
        assertThrows(IllegalArgumentException.class, () -> new Question(Difficulty.EASY, "Prompt", CHOICES, -1));
        assertThrows(IllegalArgumentException.class, () -> new Question(Difficulty.EASY, "Prompt", CHOICES, 4));
        assertThrows(IllegalArgumentException.class,
                () -> new Question(Difficulty.EASY, "Prompt", List.of("A", "B", "C"), 0));
        assertThrows(IllegalArgumentException.class,
                () -> new Question(Difficulty.EASY, "Prompt", List.of("A", "B", "C", " "), 0));
        assertThrows(IllegalArgumentException.class,
                () -> new Question(Difficulty.EASY, "Prompt", List.of("A", "B", "C", " A "), 0));

        Question valid = new Question(Difficulty.EASY, "Prompt", CHOICES, 0);
        assertThrows(AccessDenied.class, () -> questions.add(null, valid));
        assertThrows(AccessDenied.class, () -> questions.update(null, 1, valid));
        assertThrows(AccessDenied.class, () -> questions.delete(null, 1));
        assertEquals(40, questions.catalog(session, "", null).questions().size());
    }

    @Test
    void exportsExcelTsvAndHandlesFormulaTextQuotingAndOverwrite() throws Exception {
        questions.add(session, new Question(Difficulty.HARD, "Épreuve \"citée\"\tsecond line\nlast line",
                List.of(" =1+2", "@literal", "choice C", "choice D"), 3));
        Path file = directory.resolve("questions.tsv");
        assertThrows(AccessDenied.class, () -> questions.exportTsv(null, file, false));
        assertFalse(Files.exists(file));
        questions.exportTsv(session, file, false);
        String exported = Files.readString(file);
        assertTrue(exported.startsWith("\uFEFFDifficulty\tCorrect choice (0-3)\tQuestion\t"));
        assertTrue(exported.contains("HARD\t3\t\"Épreuve \"\"citée\"\"\tsecond line\nlast line\""
                + "\t' =1+2\t'@literal\tchoice C\tchoice D\r\n"));
        assertThrows(java.nio.file.FileAlreadyExistsException.class, () -> questions.exportTsv(session, file, false));
        assertEquals(exported, Files.readString(file));
        questions.exportTsv(session, file, true);
        assertThrows(java.io.IOException.class, () -> questions.exportTsv(session, database.file(), true));
        assertEquals(41, reopen().catalog(session, "", null).questions().size());
    }

    @Test
    void existingGameReadsEditsAndResumesPlayWhenCategoryIsEmpty() {
        Game updated = mediumGame();
        Game empty = mediumGame();
        for (var entry : questions.catalog(session, "", Difficulty.MEDIUM).questions()) {
            questions.delete(session, entry.id());
        }
        long id = questions.add(session, new Question(Difficulty.MEDIUM, "Before editing", CHOICES, 0));
        questions.update(session, id, new Question(Difficulty.MEDIUM, "After editing", CHOICES, 1));
        landOnMediumQuestion(updated);
        assertEquals("After editing", updated.getPendingQuestion().getPrompt());
        assertEquals(1, updated.getPendingQuestion().getCorrectChoice());

        questions.delete(session, id);
        landOnMediumQuestion(empty);
        assertNull(empty.getPendingQuestion());
        assertFalse(empty.isMovePending());
        assertEquals(2, empty.getTurnNumber());
        assertTrue(empty.getMoveMessage().contains("No medium questions"));
        // An already displayed question remains answerable even if removed during that turn.
        assertEquals(ActionResult.OK, updated.answerQuestion(1));
    }

    private QuestionService reopen() {
        AdminService reopened = new AdminService(LudoDatabase.open(database.file()), false);
        session = reopened.login(EMAIL, PASSWORD.toCharArray());
        return new QuestionService(reopened);
    }

    private Game mediumGame() {
        GameConfig config = new GameConfig(List.of(new GameConfig.Slot("Red", PlayerColor.RED),
                new GameConfig.Slot("Blue", PlayerColor.BLUE)), Difficulty.MEDIUM);
        return new Game(MatchSetup.createPlayers(config, new Random(1)), Dice.scripted(1), Dice.scripted(2),
                Dice.scripted(1), new Random(1), (level, random) -> QuestionBank.pick(database, level, random));
    }

    private static void landOnMediumQuestion(Game game) {
        Piece piece = game.getCurrentPlayer().getPieces().get(0);
        BoardGeometry board = game.getBoardGeometry();
        int progress = IntStream.range(2, board.getHomeEntryProgress(PlayerColor.RED))
                .filter(index -> board.getSpecialSquare(board.getTrackIndex(PlayerColor.RED, index))
                        == BoardGeometry.SpecialSquare.MEDIUM_QUESTION)
                .findFirst().orElseThrow();
        piece.placeAtProgress(progress - 1);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(piece));
    }
}
