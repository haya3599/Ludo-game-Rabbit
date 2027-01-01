package Controller;

import Model.Difficulty;
import Model.GameHistoryCsvStore;
import Model.GameHistoryEntry;
import View.GameHistoryScreen;
import View.HomeScreen;
import View.HowToPlayScreen;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.border.CompoundBorder;
import javax.swing.border.LineBorder;
import javax.swing.text.BadLocationException;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.ComponentEvent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class HomeScreensTest {
    @TempDir Path historyDirectory;

    @Test
    void historyTableKeepsStripedRowsSelectionAndFrameWhenScrolling() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GameHistoryScreen screen = new GameHistoryScreen(() -> {});
            JLabel title = descendants(screen).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                    .filter(label -> "Game History".equals(label.getText())).findFirst().orElseThrow();
            assertNotNull(title.getIcon());
            assertEquals(36, title.getIcon().getIconHeight());

            LocalDateTime finish = LocalDateTime.of(2026, 12, 10, 12, 34, 56);
            screen.showHistory(java.util.stream.IntStream.rangeClosed(1, 30)
                    .mapToObj(id -> new GameHistoryEntry(id, Difficulty.HARD, finish,
                            List.of("W".repeat(100), "Noa"), 120)).toList());
            JTable table = find(screen, JTable.class);
            JScrollPane scroll = find(screen, JScrollPane.class);
            Color first = table.prepareRenderer(table.getCellRenderer(0, 0), 0, 0).getBackground();
            Color second = table.prepareRenderer(table.getCellRenderer(1, 0), 1, 0).getBackground();
            assertNotEquals(first, second);
            assertEquals(first, table.prepareRenderer(table.getCellRenderer(2, 0), 2, 0).getBackground());
            table.setRowSelectionInterval(1, 1);
            assertEquals(table.getSelectionBackground(),
                    table.prepareRenderer(table.getCellRenderer(1, 0), 1, 0).getBackground());
            assertEquals(32, table.getRowHeight());

            CompoundBorder frame = (CompoundBorder) scroll.getBorder();
            LineBorder outer = (LineBorder) frame.getOutsideBorder();
            LineBorder inner = (LineBorder) ((CompoundBorder) frame.getInsideBorder()).getInsideBorder();
            assertEquals(new Color(236, 187, 91), outer.getLineColor());
            assertEquals(outer.getLineColor(), inner.getLineColor());
            assertEquals(1, outer.getThickness());
            assertEquals(1, inner.getThickness());
            for (Dimension size : List.of(new Dimension(1000, 690), new Dimension(760, 520))) {
                screen.setSize(size);
                layout(screen);
                assertPositiveAndWithin(SwingUtilities.convertRectangle(
                        scroll.getParent(), scroll.getBounds(), screen), size);
                assertTrue(scroll.getHorizontalScrollBar().isVisible());
                assertTrue(scroll.getVerticalScrollBar().isVisible());
                assertPositiveAndWithin(scroll.getHorizontalScrollBar().getBounds(), scroll.getSize());
                assertPositiveAndWithin(scroll.getVerticalScrollBar().getBounds(), scroll.getSize());
                assertTrue(button(screen, "Back to Home").isEnabled());
            }
        });
    }

    @Test
    void firstHistoryOpeningWaitsForSubmittedSave() throws Exception {
        GameHistoryCsvStore history = new GameHistoryCsvStore(historyDirectory.resolve("game-history.csv"));
        LocalDateTime finish = LocalDateTime.of(2026, 12, 10, 12, 34, 56);
        JPanel cards = historyCards(history);
        Runnable markSaveFinished = history.registerPendingSave();
        var releaseSave = new CompletableFuture<Void>();
        var save = releaseSave.thenRunAsync(() -> {
            try {
                history.saveCompletedGame(Difficulty.HARD, finish, List.of("Noa", "Safa"), 120);
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            } finally {
                markSaveFinished.run();
            }
        });
        try {
            openHistory(cards);
            // Give an unblocked reader time to show an empty file while the write is held.
            Thread.sleep(250);
            SwingUtilities.invokeAndWait(() -> assertTrue(hasHistoryMessage(cards, "Loading game history…")));
        } finally {
            releaseSave.complete(null);
        }

        save.get(5, TimeUnit.SECONDS);
        awaitOnEdt(() -> descendants(find(cards, GameHistoryScreen.class)).anyMatch(JTable.class::isInstance));
        SwingUtilities.invokeAndWait(() -> assertEquals(
                List.of("10/12/2026 12:34:56", "Hard", "Noa", "Safa", "", "", "00:02:00"),
                historyRow(find(cards, JTable.class), 0)));
    }

    @Test
    void failedPendingSaveReleasesHistoryAndPreservesExistingRows() throws Exception {
        GameHistoryCsvStore history = new GameHistoryCsvStore(historyDirectory.resolve("game-history.csv"));
        LocalDateTime finish = LocalDateTime.of(2026, 12, 10, 12, 34, 56);
        history.save(new GameHistoryEntry(Long.MAX_VALUE, Difficulty.EASY, finish, List.of("Mor", "Noy"), 59));
        JPanel cards = historyCards(history);
        Runnable markSaveFinished = history.registerPendingSave();
        var releaseSave = new CompletableFuture<Void>();
        var save = releaseSave.thenRunAsync(() -> {
            try {
                assertThrows(IOException.class,
                        () -> history.saveCompletedGame(Difficulty.HARD, finish, List.of("Noa", "Safa"), 120));
            } finally {
                markSaveFinished.run();
            }
        });
        try {
            openHistory(cards);
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(hasHistoryMessage(cards, "Loading game history…"));
                button(find(cards, GameHistoryScreen.class), "Back to Home").doClick(0);
                assertTrue(find(cards, HomeScreen.class).isVisible());
            });
            openHistory(cards);
        } finally {
            releaseSave.complete(null);
        }

        save.get(5, TimeUnit.SECONDS);
        awaitOnEdt(() -> descendants(find(cards, GameHistoryScreen.class)).anyMatch(JTable.class::isInstance));
        SwingUtilities.invokeAndWait(() -> {
            JTable table = find(cards, JTable.class);
            assertEquals(1, table.getRowCount());
            assertEquals("Mor", table.getValueAt(0, 2));
        });
    }

    @Test
    void opensEmptyHistoryReturnsHomeAndReloadsCompletedGames() throws Exception {
        Path file = historyDirectory.resolve("game-history.csv");
        GameHistoryCsvStore history = new GameHistoryCsvStore(file);
        JPanel cards = historyCards(history);
        openHistory(cards);
        awaitOnEdt(() -> hasHistoryMessage(cards, "No completed games yet."));
        assertFalse(Files.exists(file));
        SwingUtilities.invokeAndWait(() -> {
            GameHistoryScreen screen = find(cards, GameHistoryScreen.class);
            assertTrue(screen.isVisible());
            button(screen, "Back to Home").doClick(0);
            assertTrue(find(cards, HomeScreen.class).isVisible());
        });

        LocalDateTime finish = LocalDateTime.of(2026, 12, 10, 12, 34, 56);
        history.saveCompletedGame(Difficulty.EASY, finish.minusDays(1), List.of("Mor", "Noy"), 59);
        history.saveCompletedGame(Difficulty.HARD, finish, List.of("Noa", "Safa", "Mor", "Noy"), 3_904);
        history.saveCompletedGame(Difficulty.MEDIUM, finish, List.of("Safa", "Noa"), 60);
        openHistory(cards);
        awaitOnEdt(() -> descendants(find(cards, GameHistoryScreen.class)).anyMatch(JTable.class::isInstance));
        SwingUtilities.invokeAndWait(() -> {
            JTable table = find(cards, JTable.class);
            assertEquals(3, table.getRowCount());
            assertEquals(List.of("10/12/2026 12:34:56", "Medium", "Safa", "Noa", "", "", "00:01:00"),
                    historyRow(table, 0));
            assertEquals(List.of("10/12/2026 12:34:56", "Hard", "Noa", "Safa", "Mor", "Noy", "01:05:04"),
                    historyRow(table, 1));
            assertEquals("Easy", table.getValueAt(2, 1));
            assertFalse(table.isCellEditable(0, 0));
        });
    }

    @Test
    void reportsHistoryReadErrorAndKeepsReturnHomeAvailable() throws Exception {
        Path file = historyDirectory.resolve("game-history.csv");
        Files.writeString(file, "unrecognized header");
        JPanel cards = historyCards(new GameHistoryCsvStore(file));

        openHistory(cards);
        awaitOnEdt(() -> hasHistoryMessage(cards, "Game history could not be loaded."));
        SwingUtilities.invokeAndWait(() -> {
            button(find(cards, GameHistoryScreen.class), "Back to Home").doClick(0);
            assertTrue(find(cards, HomeScreen.class).isVisible());
        });
        assertEquals("unrecognized header", Files.readString(file));
    }

    private static JPanel historyCards(GameHistoryCsvStore history) throws Exception {
        CardLayout layout = new CardLayout();
        JPanel cards = new JPanel(layout);
        SwingUtilities.invokeAndWait(() -> HomeScreens.register((id, screen) -> {
            descendants(cards).filter(child -> id.name().equals(child.getName())).findFirst()
                    .ifPresent(cards::remove);
            screen.setName(id.name());
            cards.add(screen, id.name());
        }, id -> layout.show(cards, id.name()), () -> {}, history));
        return cards;
    }

    private static void openHistory(JPanel cards) throws Exception {
        SwingUtilities.invokeAndWait(() -> button(find(cards, HomeScreen.class), "GAME HISTORY").doClick(0));
    }

    private static boolean hasHistoryMessage(JPanel cards, String message) {
        return descendants(find(cards, GameHistoryScreen.class)).filter(JLabel.class::isInstance)
                .map(JLabel.class::cast).anyMatch(label -> message.equals(label.getText()));
    }

    private static List<Object> historyRow(JTable table, int row) {
        return java.util.stream.IntStream.range(0, table.getColumnCount())
                .mapToObj(column -> table.getValueAt(row, column)).toList();
    }

    private static void awaitOnEdt(BooleanSupplier condition) {
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            AtomicBoolean ready = new AtomicBoolean();
            while (!ready.get()) {
                SwingUtilities.invokeAndWait(() -> ready.set(condition.getAsBoolean()));
                if (!ready.get()) Thread.sleep(10);
            }
        });
    }

    @Test
    void opensHowToPlayReturnsHomeAndPreservesNewGameNavigation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            CardLayout layout = new CardLayout();
            JPanel cards = new JPanel(layout);
            JPanel previousSetup = new JPanel();
            cards.add(previousSetup, ScreenId.SETUP.name());
            JPanel setup = new JPanel();
            JPanel management = new JPanel();
            cards.add(management, ScreenId.ADMIN.name());
            HomeScreens.register((id, screen) -> cards.add(screen, id.name()),
                    id -> layout.show(cards, id.name()),
                    () -> {
                        cards.remove(previousSetup);
                        cards.add(setup, ScreenId.SETUP.name());
                    });

            HomeScreen home = find(cards, HomeScreen.class);
            HowToPlayScreen guide = find(cards, HowToPlayScreen.class);
            layout.show(cards, ScreenId.HOME.name());
            assertTrue(home.isVisible());

            button(home, "How to Play").doClick(0);
            assertTrue(guide.isVisible());
            assertFalse(home.isVisible());
            assertFalse(previousSetup.isVisible());

            button(guide, "Back to Home").doClick(0);
            assertTrue(home.isVisible());
            assertFalse(guide.isVisible());
            assertNull(setup.getParent());

            assertEquals(1, button(home, "GAME HISTORY").getActionListeners().length);
            assertEquals(1, button(home, "QUESTION MANAGEMENT").getActionListeners().length);
            button(home, "NEW GAME").doClick(0);
            assertTrue(setup.isVisible());
            assertSame(cards, setup.getParent());
            assertNull(previousSetup.getParent());
            assertFalse(home.isVisible());
            assertFalse(guide.isVisible());

            layout.show(cards, ScreenId.HOME.name());
            button(home, "QUESTION MANAGEMENT").doClick(0);
            assertTrue(management.isVisible());
            assertFalse(home.isVisible());
        });
    }

    @Test
    void guideShowsRequiredSectionsAndExplainsSpecialSquares() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            HowToPlayScreen guide = new HowToPlayScreen(() -> {});
            StringBuilder lessons = new StringBuilder();
            for (String topic : List.of("Game Objective", "Starting a Game", "Dice Rules", "Moving Pieces",
                    "Captures and Blocks", "Question Squares", "Surprise Squares", "Difficulty Levels",
                    "Playing with AI", "Winning")) {
                button(guide, topic).doClick(0);
                lessons.append(topic).append(" ").append(guideText(find(guide, JEditorPane.class))).append(" ");
                assertTrue(button(guide, topic).isSelected());
            }
            String text = lessons.toString();
            for (String required : List.of(
                    "Game Objective", "Starting a Game", "Basic Dice Rules", "Moving Pieces",
                    "Captures and Protection", "Difficulty Levels", "Special Squares",
                    "Winning and Final Rankings", "2–4 players", "different colour",
                    "Choose Easy, Medium, or Hard, then select Start Game", "Regular 6",
                    "grants an extra roll", "would overshoot final home", "The third 6 is canceled",
                    "must match the steps still needed", "Double Block",
                    "Easy uses Regular Dice", "Medium adds Boost Dice", "Boost Dice (1–3)",
                    "Hard pairs Regular Dice", "UltraBoost Dice",
                    "Shared-track movement = Regular Dice × (Multiplier Die − 1)", "determines castle exit",
                    "A piece already on its home track moves by the Regular Dice alone",
                    "A # on a coloured track square marks", "Stars protect pieces from capture on all boards, as do # start squares",
                    "Landing on an unprotected track square", "A player finishes",
                    "only one player is still unfinished", "that player ranks last")) {
                assertTrue(text.contains(required), () -> "The guide is missing \"" + required + "\"");
            }
            assertTrue(text.contains("A Double Block forms when at least two pieces"));
            assertTrue(text.contains("If none of your pieces can make a full move"));
            assertTrue(text.contains("Question squares (?) draw a random question"));
            assertTrue(text.contains("Surprise squares trigger a random effect"));
        });
    }

    @Test
    void homeButtonAvoidsTheArtworkAndGuideFitsAtDifferentSizes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            HomeScreen home = new HomeScreen();
            HowToPlayScreen guide = new HowToPlayScreen(() -> {});
            JButton help = button(home, "How to Play");
            JButton back = button(guide, "Back to Home");
            JScrollPane scroll = find(guide, JScrollPane.class);
            JButton last = button(guide, "Winning");

            for (Dimension size : List.of(new Dimension(1000, 690), new Dimension(1160, 775),
                    new Dimension(760, 520))) {
                home.setSize(size);
                home.dispatchEvent(new ComponentEvent(home, ComponentEvent.COMPONENT_RESIZED));
                Rectangle helpBounds = help.getBounds();
                assertPositiveAndWithin(helpBounds, size);
                assertTrue(helpBounds.x > size.width * 0.75);
                assertTrue(helpBounds.y < size.height * 0.25);
                for (Component item : home.getComponents()) {
                    if (item != help) assertFalse(helpBounds.intersects(item.getBounds()));
                }

                guide.setSize(size);
                layout(guide);
                Rectangle backBounds = SwingUtilities.convertRectangle(back.getParent(), back.getBounds(), guide);
                assertPositiveAndWithin(backBounds, size);
                Rectangle viewport = SwingUtilities.convertRectangle(scroll.getParent(), scroll.getBounds(), guide);
                assertFalse(backBounds.intersects(viewport));
                assertFalse(scroll.getHorizontalScrollBar().isVisible());
                assertEquals(size.width < 900, scroll.getVerticalScrollBar().isVisible());
                Rectangle lastBounds = SwingUtilities.convertRectangle(last.getParent(), last.getBounds(), guide);
                assertPositiveAndWithin(lastBounds, size);
                assertFalse(viewport.intersects(lastBounds));
            }
        });
    }

    private static String guideText(JEditorPane pane) {
        try {
            return pane.getDocument().getText(0, pane.getDocument().getLength()).replaceAll("\\s+", " ").trim();
        } catch (BadLocationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void assertPositiveAndWithin(Rectangle bounds, Dimension size) {
        assertFalse(bounds.isEmpty());
        assertTrue(new Rectangle(size).contains(bounds));
    }

    private static JButton button(Container root, String text) {
        return descendants(root).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    private static <T extends JComponent> T find(Container root, Class<T> type) {
        return descendants(root).filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static Stream<Component> descendants(Container root) {
        return Arrays.stream(root.getComponents()).flatMap(child -> child instanceof Container container
                ? Stream.concat(Stream.of(child), descendants(container)) : Stream.of(child));
    }

    private static void layout(Container parent) {
        parent.doLayout();
        for (Component child : parent.getComponents()) {
            if (child instanceof Container container) layout(container);
        }
    }
}
