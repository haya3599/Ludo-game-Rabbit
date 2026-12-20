package Model;

import Model.AdminService.AccessDenied;
import Model.AdminService.Session;
import Model.QuestionService.Catalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static Model.Difficulty.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Iteration 3 individual tests for Question Management.
 *
 * @author Malak Sabbah
 */
class QuestionServiceMalakTest {
    private static final String EMAIL = "tester@example.test";
    private static final String PASSWORD = "Test only question bank";
    private static final List<String> CHOICES = List.of("Red", "Blue", "Green", "Yellow");

    @TempDir Path directory;
    private LudoDatabase database;
    private AdminService administrators;
    private Session session;
    private QuestionService questions;

    @BeforeEach
    void openEmptyQuestionBank() {
        database = LudoDatabase.openWithoutDemo(directory.resolve("bank.sqlite3"));
        // Remove bundled examples only from this test's fresh @TempDir database.
        database.write(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM questions");
            }
            return null;
        });
        administrators = new AdminService(database, true);
        session = administrators.createInitialSuperAdmin("Tester", EMAIL, PASSWORD.toCharArray());
        questions = new QuestionService(administrators);
    }

    @Test
    @DisplayName("UT-01 • A null search still filters by difficulty and preserves ID order")
    void nullSearchKeepsDifficultyFilterAndIdOrder() {
        // Arrange
        questions.add(session, new Question(EASY, "Zulu", CHOICES, 0));
        questions.add(session, new Question(HARD, "Bravo", CHOICES, 1));
        questions.add(session, new Question(EASY, "Alpha", CHOICES, 2));

        // Act
        Catalog result = questions.catalog(session, null, EASY);

        // Assert
        assertEquals(List.of("Zulu", "Alpha"), prompts(result));
    }

    @Test
    @DisplayName("UT-02 • Literal wildcard characters in several choices yield one match")
    void searchMatchesPercentAndUnderscoreLiterally() {
        // Arrange
        questions.add(session, new Question(MEDIUM, "Symbols",
                List.of("A%_B", "C%_D", "E", "F"), 0));
        questions.add(session, new Question(MEDIUM, "Near miss",
                List.of("A%XB", "C_D", "E", "F"), 1));

        // Act
        Catalog result = questions.catalog(session, "%_", null);

        // Assert
        assertEquals(List.of("Symbols"), prompts(result));
    }

    @Test
    @DisplayName("UT-03 • Zero search results retain all bank totals including a zero count")
    void noMatchRetainsUnfilteredDifficultyCounts() {
        // Arrange
        questions.add(session, new Question(EASY, "First", CHOICES, 0));
        questions.add(session, new Question(EASY, "Second", CHOICES, 1));
        questions.add(session, new Question(HARD, "Third", CHOICES, 2));

        // Act
        Catalog result = questions.catalog(session, "absent", EASY);

        // Assert
        assertTrue(result.questions().isEmpty());
        assertEquals(Map.of(EASY, 2, MEDIUM, 0, HARD, 1), result.counts());
    }

    @Test
    @DisplayName("UT-04 • A catalog is a read-only snapshot")
    void catalogRemainsReadOnlyAfterAnotherInsert() {
        // Arrange
        questions.add(session, new Question(MEDIUM, "Original", CHOICES, 0));
        Catalog snapshot = questions.catalog(session, "", null);

        // Act
        questions.add(session, new Question(MEDIUM, "Later", CHOICES, 1));

        // Assert
        assertEquals(List.of("Original"), prompts(snapshot));
        assertEquals(1, snapshot.counts().get(MEDIUM));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.questions().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.counts().put(MEDIUM, 0));
    }

    @Test
    @DisplayName("UT-05 • An authorized null insert fails without creating a row")
    void addRejectsNullWithoutInserting() {
        // Arrange
        Question missing = null;

        // Act
        var error = assertThrowsExactly(NullPointerException.class, () -> questions.add(session, missing));

        // Assert
        assertEquals("Question is required.", error.getMessage());
        assertTrue(questions.catalog(session, "", null).questions().isEmpty());
    }

    @Test
    @DisplayName("UT-06 • Updating by ID changes only the selected duplicate")
    void updateTargetsOnlyOneOfTwoIdenticalQuestions() {
        // Arrange
        Question original = new Question(EASY, "Pick a color", CHOICES, 0);
        long firstId = questions.add(session, original);
        long secondId = questions.add(session, original);
        Question replacement = new Question(HARD, "Pick a number", List.of("1", "2", "3", "4"), 3);

        // Act
        questions.update(session, secondId, replacement);

        // Assert
        var rows = questions.catalog(session, "", null).questions();
        assertEquals(2, rows.size());
        assertEntry(firstId, original, rows.get(0));
        assertEntry(secondId, replacement, rows.get(1));
    }

    @Test
    @DisplayName("UT-07 • A logged-out session cannot delete an existing question")
    void deleteRejectsLoggedOutSessionAndKeepsRow() {
        // Arrange
        Question original = new Question(HARD, "Keep me", CHOICES, 3);
        long id = questions.add(session, original);
        administrators.logout(session);

        // Act
        assertThrowsExactly(AccessDenied.class, () -> questions.delete(session, id));

        // Assert
        Session reader = administrators.login(EMAIL, PASSWORD.toCharArray());
        var rows = questions.catalog(reader, "", null).questions();
        assertEquals(1, rows.size());
        assertEntry(id, original, rows.get(0));
    }

    @Test
    @DisplayName("UT-08 • Exporting an empty bank writes exactly the UTF-8 header")
    void emptyBankExportsOnlyTheCompleteHeader() throws IOException {
        // Arrange
        Path target = directory.resolve("empty.tsv");
        String header = "\uFEFFDifficulty\tCorrect choice (0-3)\tQuestion\tChoice A\tChoice B\tChoice C\tChoice D\r\n";

        // Act
        questions.exportTsv(session, target, false);

        // Assert
        assertArrayEquals(header.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(target));
    }

    @Test
    @DisplayName("UT-09 • Export protects SQLite companion files even with overwrite enabled")
    void exportRejectsSqliteSidecarPaths() {
        // Arrange
        Path file = database.file();
        for (String suffix : List.of("-journal", "-wal", "-shm")) {
            Path target = file.resolveSibling(file.getFileName() + suffix);

            // Act
            var error = assertThrowsExactly(IOException.class,
                    () -> questions.exportTsv(session, target, true), suffix);

            // Assert
            assertEquals("Choose a destination outside the database files.", error.getMessage(), suffix);
            assertTrue(Files.notExists(target), suffix);
        }
    }

    @Test
    @DisplayName("UT-10 • Export quotes full-width formula prefixes and a leading BOM as text")
    void exportEscapesFullWidthFormulaPrefixesAndBom() throws IOException {
        // Arrange
        Path target = directory.resolve("prefixes.tsv");
        questions.add(session, new Question(MEDIUM, "＝2+3",
                List.of("＋7", "－8", "＠SUM", "\uFEFFnote"), 2));

        // Act
        questions.exportTsv(session, target, false);

        // Assert
        List<String> lines = Files.readAllLines(target, StandardCharsets.UTF_8);
        assertEquals(2, lines.size());
        assertEquals("MEDIUM\t2\t'＝2+3\t'＋7\t'－8\t'＠SUM\t'\uFEFFnote", lines.get(1));
    }

    private static List<String> prompts(Catalog catalog) {
        return catalog.questions().stream().map(entry -> entry.question().getPrompt()).toList();
    }

    private static void assertEntry(long id, Question expected, QuestionService.Entry actual) {
        assertEquals(id, actual.id());
        assertEquals(expected.getDifficulty(), actual.question().getDifficulty());
        assertEquals(expected.getPrompt(), actual.question().getPrompt());
        assertEquals(expected.getChoices(), actual.question().getChoices());
        assertEquals(expected.getCorrectChoice(), actual.question().getCorrectChoice());
    }
}
