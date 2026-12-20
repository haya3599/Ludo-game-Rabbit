package View;

import Model.Difficulty;
import Model.Question;
import Model.QuestionService.Catalog;
import Model.QuestionService.Entry;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class QuestionManagementScreenTest {
    private static final Entry ZEBRA = entry(2, "Zebra", Difficulty.HARD);
    private static final Entry ANT = entry(1, "Ant", Difficulty.EASY);
    private static final Catalog ALL = new Catalog(List.of(ZEBRA, ANT),
            Map.of(Difficulty.EASY, 1, Difficulty.MEDIUM, 0, Difficulty.HARD, 1));

    @Test
    void compactAndWideLayoutsKeepControlsAndAllColumnsInView() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var screen = screen(new AtomicReference<>(), new AtomicReference<>());
            for (Dimension size : List.of(new Dimension(754, 522), new Dimension(1164, 782),
                    new Dimension(1536, 850))) {
                screen.setSize(size);
                layout(screen);
                JLabel heading = label(screen, "Question Management");
                assertTrue(heading.getWidth() >= heading.getFontMetrics(heading.getFont()).stringWidth(heading.getText()),
                        "Question Management title at " + size);
                for (String title : List.of("Dashboard", "Log Out", "Add Question", "Export TSV")) {
                    JButton button = components(screen).filter(JButton.class::isInstance).map(JButton.class::cast)
                            .filter(item -> title.equals(item.getText())).findFirst().orElseThrow();
                    Rectangle bounds = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), screen);
                    assertTrue(new Rectangle(size).contains(bounds), title + " at " + size);
                    assertEquals(44, bounds.height, title);
                    assertTrue(bounds.width >= button.getMinimumSize().width, title + " text at " + size);
                }
                JTable table = find(screen, JTable.class);
                assertEquals(4, table.getColumnCount());
                assertEquals(table.getParent().getWidth(), table.getColumnModel().getTotalColumnWidth());
            }
        });
    }

    @Test
    void filteringPreservesBankCountsAndSortedRowActionsUseTheMatchingEntry() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var edited = new AtomicReference<Entry>();
            var deleted = new AtomicReference<Entry>();
            var screen = screen(edited, deleted);
            JTable table = find(screen, JTable.class);
            table.getRowSorter().toggleSortOrder(0);
            assertEquals("Ant", table.getValueAt(0, 0));
            clickRowAction(table, 0, "Edit question");
            assertSame(ANT, edited.get());
            clickRowAction(table, 1, "Delete question");
            assertSame(ZEBRA, deleted.get());

            find(screen, JComboBox.class).setSelectedIndex(3);
            find(screen, JTextField.class).setText("ze");
            assertEquals(1, table.getRowCount());
            assertEquals("Zebra", table.getValueAt(0, 0));
            assertEquals("2", ((JLabel) label(screen, "Total Questions").getLabelFor()).getText());
            assertEquals("1", ((JLabel) label(screen, "Easy Questions").getLabelFor()).getText());
            assertEquals("0", ((JLabel) label(screen, "Medium Questions").getLabelFor()).getText());
            assertEquals("1", ((JLabel) label(screen, "Hard Questions").getLabelFor()).getText());
            assertNotNull(label(screen, "Showing 1 of 2 questions"));
        });
    }

    private static QuestionManagementScreen screen(AtomicReference<Entry> edited, AtomicReference<Entry> deleted) {
        return new QuestionManagementScreen(ALL, "", null, (term, difficulty) -> new Catalog(
                ALL.questions().stream().filter(entry -> difficulty == null || entry.question().getDifficulty() == difficulty)
                        .filter(entry -> entry.question().getPrompt().toLowerCase(java.util.Locale.ROOT).contains(term))
                        .toList(), ALL.counts()), () -> {}, edited::set, deleted::set, () -> {}, () -> {}, () -> {});
    }

    private static void clickRowAction(JTable table, int row, String name) {
        assertTrue(table.editCellAt(row, 3));
        components(table.getEditorComponent()).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> name.equals(button.getAccessibleContext().getAccessibleName()))
                .findFirst().orElseThrow().doClick(0);
    }

    private static Entry entry(long id, String prompt, Difficulty difficulty) {
        return new Entry(id, new Question(difficulty, prompt, List.of("A", "B", "C", "D"), 0));
    }

    private static JLabel label(Container screen, String text) {
        return components(screen).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .filter(label -> text.equals(label.getText())).findFirst().orElseThrow();
    }

    private static <T> T find(Container screen, Class<T> type) {
        return components(screen).filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static Stream<Component> components(Component component) {
        if (component instanceof Container container) {
            return Stream.concat(Stream.of(component), Arrays.stream(container.getComponents())
                    .flatMap(QuestionManagementScreenTest::components));
        }
        return Stream.of(component);
    }

    private static void layout(Container container) {
        container.doLayout();
        for (Component component : container.getComponents()) {
            if (component instanceof Container child) {
                layout(child);
            }
        }
    }
}
