package View;

import Model.Difficulty;
import Model.LudoDatabase.StorageException;
import Model.Question;
import View.QuestionUi.Symbol;
import View.QuestionUi.Tone;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsDevice.WindowTranslucency;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.Window;
import java.util.List;
import java.util.function.Consumer;

import static View.QuestionUi.*;

/** Modal editor and confirmation for question catalog actions. */
final class QuestionDialogs {
    private QuestionDialogs() {}

    static void editor(Component parent, Question existing, Difficulty defaultDifficulty,
                       Consumer<Question> save, Runnable saved) {
        boolean adding = existing == null;
        Sheet sheet = new Sheet(parent, adding ? "Add Question" : "Edit Question", adding ? Symbol.ADD : Symbol.EDIT,
                GOLD);
        JTextArea prompt = area(adding ? "" : existing.getPrompt(), 3, 36);
        sheet.form.add(field("Question", textBox(prompt), prompt));
        sheet.form.add(Box.createVerticalStrut(15));

        List<JTextArea> choices = List.of(area("", 2, 16), area("", 2, 16), area("", 2, 16), area("", 2, 16));
        JPanel answerGrid = transparent(new GridLayout(2, 2, 12, 10));
        for (int index = 0; index < choices.size(); index++) {
            JTextArea choice = choices.get(index);
            if (!adding) {
                choice.setText(existing.getChoices().get(index));
                choice.setCaretPosition(0);
            }
            answerGrid.add(field("Choice " + (char) ('A' + index), textBox(choice), choice));
        }
        sheet.form.add(answerGrid);
        sheet.form.add(Box.createVerticalStrut(15));

        JComboBox<String> difficulty = combo(new String[]{"Easy", "Medium", "Hard"});
        Difficulty level = adding ? defaultDifficulty : existing.getDifficulty();
        difficulty.setSelectedIndex(level == null ? 0 : level.ordinal());
        JComboBox<String> correct = combo(new String[]{"Select an answer", "Choice A", "Choice B", "Choice C", "Choice D"});
        correct.setSelectedIndex(adding ? 0 : existing.getCorrectChoice() + 1);
        JPanel metadata = transparent(new GridLayout(1, 2, 12, 0));
        metadata.add(field("Difficulty", comboBox(difficulty), difficulty));
        metadata.add(field("Correct answer", comboBox(correct), correct));
        sheet.form.add(metadata);

        JTextArea error = area("", 2, 15);
        error.setOpaque(false);
        error.setFont(font(Font.PLAIN, 13));
        error.setBorder(BorderFactory.createEmptyBorder(5, 0, 2, 10));
        error.setEditable(false);
        error.setFocusable(false);
        error.setForeground(RED);
        error.setVisible(false);
        sheet.footer.add(error, BorderLayout.CENTER);
        JButton saveButton = button("Save Question", null, Tone.GOLD, () -> {
            try {
                Question question = new Question(Difficulty.values()[difficulty.getSelectedIndex()], prompt.getText(),
                        choices.stream().map(JTextArea::getText).toList(), correct.getSelectedIndex() - 1);
                save.accept(question);
                sheet.dialog.dispose();
                saved.run();
            } catch (IllegalArgumentException | SecurityException | StorageException exception) {
                error.setText(AdminForms.message(exception));
                error.setVisible(true);
            }
        });
        sheet.actions.add(button("Cancel", null, Tone.SECONDARY, sheet.dialog::dispose));
        sheet.actions.add(saveButton);
        sheet.show(606, saveButton, prompt);
    }

    static boolean confirmDelete(Component parent, Question question) {
        Sheet sheet = new Sheet(parent, "Delete Question", Symbol.DELETE, RED);
        JTextArea warning = area("Permanently remove this question from the question bank?", 2, 32);
        warning.setForeground(MUTED);
        warning.setOpaque(false);
        warning.setBorder(null);
        warning.setEditable(false);
        warning.setFocusable(false);
        sheet.form.add(warning);
        sheet.form.add(Box.createVerticalStrut(9));
        JTextArea preview = area(question.getPrompt(), 3, 32);
        preview.setEditable(false);
        preview.setCaretPosition(0);
        sheet.form.add(textBox(preview));

        boolean[] confirmed = {false};
        JButton cancel = button("Cancel", null, Tone.SECONDARY, sheet.dialog::dispose);
        sheet.actions.add(cancel);
        sheet.actions.add(button("Delete Question", Symbol.DELETE, Tone.DANGER, () -> {
            confirmed[0] = true;
            sheet.dialog.dispose();
        }));
        sheet.show(468, cancel, cancel);
        return confirmed[0];
    }

    private static JTextArea area(String value, int rows, int columns) {
        JTextArea area = new JTextArea(value, rows, columns);
        inputText(area);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private static JPanel textBox(JTextArea area) {
        area.setOpaque(false);
        JScrollPane scroll = scroll(area, INPUT);
        scroll.getViewport().setOpaque(false);
        scroll.setFocusable(false);
        JPanel box = inputShell(scroll, area);
        box.setBorder(BorderFactory.createEmptyBorder(5, 3, 5, 3));
        return box;
    }

    private static JPanel comboBox(JComboBox<String> combo) {
        JPanel shell = inputShell(combo, combo);
        shell.setPreferredSize(new Dimension(170, 42));
        return shell;
    }

    private static JPanel field(String name, JComponent input, JComponent target) {
        JPanel field = transparent(new BorderLayout(0, 6));
        JLabel caption = text(name, TEXT, Font.BOLD, 13);
        caption.setLabelFor(target);
        field.add(caption, BorderLayout.NORTH);
        field.add(input);
        return field;
    }

    private static final class Sheet {
        private final Component parent;
        private final JDialog dialog;
        private final FormBody form = new FormBody();
        private final JPanel footer = transparent(new BorderLayout());
        private final JPanel actions = transparent(new FlowLayout(FlowLayout.RIGHT, 8, 0));

        Sheet(Component parent, String title, Symbol glyph, Color accent) {
            this.parent = parent;
            Window owner = SwingUtilities.getWindowAncestor(parent);
            dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
            dialog.setUndecorated(true);
            dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            var device = dialog.getGraphicsConfiguration().getDevice();
            if (device.isWindowTranslucencySupported(WindowTranslucency.PERPIXEL_TRANSLUCENT)) {
                dialog.setBackground(new Color(0, 0, 0, 0));
            }
            JPanel body = rounded(new BorderLayout(0, 18), new Color(47, 34, 63), SURFACE, OUTLINE, 25, true);
            body.setBorder(BorderFactory.createEmptyBorder(19, 23, 20, 23));
            JPanel heading = transparent(new BorderLayout(12, 0));
            JPanel mark = rounded(new BorderLayout(), new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 28),
                    new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 20), null, 13, false);
            mark.setPreferredSize(new Dimension(42, 42));
            JLabel icon = new JLabel(icon(glyph, 21, accent));
            icon.setHorizontalAlignment(SwingConstants.CENTER);
            mark.add(icon);
            heading.add(mark, BorderLayout.WEST);
            JLabel label = text(title, TEXT, Font.BOLD, 25);
            label.setFont(new Font("Georgia", Font.BOLD, 25));
            heading.add(label);
            JButton close = button("", Symbol.CLOSE, Tone.QUIET, dialog::dispose);
            close.getAccessibleContext().setAccessibleName("Close dialog");
            close.setToolTipText("Close");
            JPanel closeHolder = transparent(new FlowLayout(FlowLayout.RIGHT, 0, 4));
            closeHolder.add(close);
            heading.add(closeHolder, BorderLayout.EAST);
            body.add(heading, BorderLayout.NORTH);
            JScrollPane scroll = scroll(form, SURFACE);
            scroll.getViewport().setOpaque(false);
            body.add(scroll);
            footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, OUTLINE),
                    BorderFactory.createEmptyBorder(13, 0, 0, 0)));
            footer.add(actions, BorderLayout.EAST);
            body.add(footer, BorderLayout.SOUTH);
            dialog.setContentPane(body);
        }

        void show(int width, JButton defaultButton, JComponent initialFocus) {
            dialog.getRootPane().setDefaultButton(defaultButton);
            dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                    JComponent.WHEN_IN_FOCUSED_WINDOW);
            dialog.pack();
            Rectangle work = MainFrame.workingBounds(dialog.getGraphicsConfiguration());
            dialog.setSize(Math.min(width, work.width - 24), Math.min(dialog.getHeight(), work.height - 24));
            dialog.setLocationRelativeTo(parent);
            int x = Math.max(work.x, Math.min(dialog.getX(), work.x + work.width - dialog.getWidth()));
            int y = Math.max(work.y, Math.min(dialog.getY(), work.y + work.height - dialog.getHeight()));
            dialog.setLocation(x, y);
            SwingUtilities.invokeLater(initialFocus::requestFocusInWindow);
            RoyalEventDialog.showDimmed(parent, dialog);
        }
    }

    private static final class FormBody extends JPanel implements Scrollable {
        FormBody() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setOpaque(false);
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 16; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(16, visible.height - 32);
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }
}
