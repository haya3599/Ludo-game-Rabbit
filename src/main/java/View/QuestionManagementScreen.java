package View;

import Model.Difficulty;
import Model.QuestionService.Catalog;
import Model.QuestionService.Entry;
import View.QuestionUi.Symbol;
import View.QuestionUi.Tone;

import javax.swing.AbstractAction;
import javax.swing.AbstractCellEditor;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToolTip;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import static View.QuestionUi.*;

/** Presentation of the live catalog. All changes go through its controller callbacks. */
final class QuestionManagementScreen extends JPanel {
    private static final Color ROW_EVEN = new Color(34, 25, 46);
    private static final Color ROW_ODD = new Color(39, 29, 53);
    private static final Color ROW_HOVER = new Color(52, 38, 69);
    private static final Color ROW_SELECTED = new Color(68, 48, 85);
    private static final int ACTIONS = 3;

    private final CatalogModel model = new CatalogModel();
    private final QuestionTable table = new QuestionTable();
    private final JLabel total = text("", TEXT, Font.BOLD, 34);
    private final JLabel easy = text("", TEXT, Font.BOLD, 34);
    private final JLabel medium = text("", TEXT, Font.BOLD, 34);
    private final JLabel hard = text("", TEXT, Font.BOLD, 34);
    private final JLabel results = text("", MUTED, Font.PLAIN, 13);

    QuestionManagementScreen(Catalog initial, String keyword, Difficulty level,
                             BiFunction<String, Difficulty, Catalog> search,
                             Runnable add, Consumer<Entry> edit, Consumer<Entry> delete, Runnable export,
                             Runnable back, Runnable logout) {
        setOpaque(false);
        setMinimumSize(new Dimension(770, 540));
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(25, 30, 20, 30));

        JPanel content = transparent(new BorderLayout(0, 22));
        add(content);

        JPanel top = transparent(new BorderLayout(0, 19));
        top.add(header(back, logout), BorderLayout.NORTH);
        JPanel cards = transparent(new GridLayout(1, 4, 12, 0));
        cards.add(statistic("Total Questions", total, Symbol.BOOK, GOLD, new Color(52, 37, 59)));
        cards.add(statistic("Easy Questions", easy, Symbol.LEAF, GREEN, new Color(37, 43, 55)));
        cards.add(statistic("Medium Questions", medium, Symbol.BOLT, AMBER, new Color(54, 39, 54)));
        cards.add(statistic("Hard Questions", hard, Symbol.FLAME, RED, new Color(53, 35, 56)));
        top.add(cards);
        content.add(top, BorderLayout.NORTH);

        JTextField query = new SearchField(keyword);
        JComboBox<String> difficulty = combo(new String[]{"All difficulties", "Easy", "Medium", "Hard"});
        difficulty.getAccessibleContext().setAccessibleName("Difficulty");
        difficulty.setSelectedIndex(level == null ? 0 : level.ordinal() + 1);
        Runnable filter = () -> AdminForms.attempt(this, () -> {
            int index = difficulty.getSelectedIndex();
            present(search.apply(query.getText(), index == 0 ? null : Difficulty.values()[index - 1]));
        });
        query.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { filter.run(); }
            @Override public void removeUpdate(DocumentEvent event) { filter.run(); }
            @Override public void changedUpdate(DocumentEvent event) { filter.run(); }
        });
        difficulty.addActionListener(event -> filter.run());

        configureTable(edit, delete);
        JPanel body = rounded(new BorderLayout(), SURFACE, SURFACE, OUTLINE, 22, true);
        body.setBorder(BorderFactory.createEmptyBorder(1, 1, 5, 1));
        body.add(toolbar(query, difficulty, export, add), BorderLayout.NORTH);
        body.add(scroll(table, SURFACE), BorderLayout.CENTER);
        JPanel footer = transparent(new BorderLayout());
        footer.setBorder(BorderFactory.createEmptyBorder(12, 17, 12, 17));
        footer.add(results);
        body.add(footer, BorderLayout.SOUTH);
        content.add(body);
        present(initial);
    }

    @Override protected void paintComponent(Graphics graphics) {
        paintBackdrop(graphics, getWidth(), getHeight());
    }

    private static JPanel header(Runnable back, Runnable logout) {
        int gap = 12;
        JLabel logo = AdminViews.rabbitLogo(60);
        JPanel nav = transparent(new GridBagLayout());
        GridBagConstraints placement = new GridBagConstraints();
        placement.insets = new Insets(0, 7, 0, 0);
        nav.add(button("Dashboard", Symbol.DASHBOARD, Tone.SECONDARY, back), placement);
        nav.add(button("Log Out", Symbol.LOG_OUT, Tone.QUIET, logout), placement);
        Font large = new Font("Georgia", Font.BOLD, 32);
        Font compact = large.deriveFont(28f);
        JLabel title = text("Question Management", TEXT, Font.BOLD, 32);
        title.setFont(large);
        JPanel header = new JPanel(new BorderLayout(gap, 0)) {
            @Override public void doLayout() {
                int titleSpace = getWidth() - nav.getPreferredSize().width - logo.getPreferredSize().width - 2 * gap;
                Font size = titleSpace >= title.getFontMetrics(large).stringWidth(title.getText()) + 8 ? large : compact;
                if (!size.equals(title.getFont())) {
                    title.setFont(size);
                }
                super.doLayout();
            }
        };
        header.setOpaque(false);
        JPanel branding = transparent(new BorderLayout(12, 0));
        branding.add(logo, BorderLayout.WEST);
        JPanel titles = transparent(new GridBagLayout());
        GridBagConstraints titlePlacement = new GridBagConstraints();
        titlePlacement.gridx = 0;
        titlePlacement.weightx = 1;
        titlePlacement.anchor = GridBagConstraints.LINE_START;
        titles.add(title, titlePlacement);
        titlePlacement.gridy = 1;
        titlePlacement.insets = new Insets(4, 0, 0, 0);
        titles.add(text("Manage the Royal Edition question bank.", MUTED, Font.PLAIN, 14), titlePlacement);
        branding.add(titles);
        header.add(branding);
        header.add(nav, BorderLayout.EAST);
        return header;
    }

    private static JPanel statistic(String title, JLabel value, Symbol glyph, Color accent, Color background) {
        JPanel card = rounded(new BorderLayout(7, 0), background, SURFACE, OUTLINE, 19, true);
        card.setBorder(BorderFactory.createEmptyBorder(14, 15, 16, 12));
        JPanel headline = transparent(new BorderLayout(0, 3));
        headline.add(value, BorderLayout.CENTER);
        JLabel label = text(title, MUTED, Font.BOLD, 13);
        label.setLabelFor(value);
        card.add(label, BorderLayout.SOUTH);
        JPanel icon = transparent(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        Color tint = new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 27);
        JPanel tile = rounded(new BorderLayout(), tint, tint, null, 12, false);
        tile.setPreferredSize(new Dimension(36, 36));
        JLabel mark = new JLabel(icon(glyph, 19, accent));
        mark.setHorizontalAlignment(SwingConstants.CENTER);
        tile.add(mark);
        icon.add(tile);
        headline.add(icon, BorderLayout.EAST);
        card.add(headline);
        return card;
    }

    private static JPanel toolbar(JTextField query, JComboBox<String> difficulty, Runnable export, Runnable add) {
        JPanel toolbar = transparent(new GridBagLayout());
        toolbar.setBorder(BorderFactory.createEmptyBorder(14, 15, 13, 15));
        JPanel searchBox = inputShell(query, query);
        searchBox.setPreferredSize(new Dimension(300, 44));
        searchBox.setMinimumSize(new Dimension(120, 44));
        JPanel filterBox = inputShell(difficulty, difficulty);
        filterBox.setPreferredSize(new Dimension(155, 44));
        filterBox.setMinimumSize(filterBox.getPreferredSize());
        GridBagConstraints placement = new GridBagConstraints();
        placement.weightx = 1;
        placement.gridx = 0;
        placement.fill = GridBagConstraints.HORIZONTAL;
        toolbar.add(searchBox, placement);
        placement.weightx = 0;
        placement.insets = new Insets(0, 9, 0, 0);
        placement.gridx++;
        toolbar.add(filterBox, placement);
        placement.gridx++;
        toolbar.add(button("Export TSV", Symbol.DOWNLOAD, Tone.SECONDARY, export), placement);
        placement.gridx++;
        toolbar.add(button("Add Question", Symbol.ADD, Tone.GOLD, add), placement);
        return toolbar;
    }

    private void configureTable(Consumer<Entry> edit, Consumer<Entry> delete) {
        table.getAccessibleContext().setAccessibleName("Questions");
        table.getAccessibleContext().setAccessibleDescription("Press Enter to edit or Delete to remove a selected question.");
        table.setFont(font(Font.PLAIN, 14));
        table.setForeground(TEXT);
        table.setBackground(SURFACE);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(51);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension());
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(0, 41));
        TableRowSorter<CatalogModel> sorter = new TableRowSorter<>(model);
        sorter.setSortable(ACTIONS, false);
        table.setRowSorter(sorter);
        table.getTableHeader().setDefaultRenderer(new HeaderRenderer());

        var columns = table.getColumnModel();
        columns.getColumn(0).setPreferredWidth(580);
        columns.getColumn(0).setMinWidth(145);
        columns.getColumn(1).setPreferredWidth(123);
        columns.getColumn(1).setMinWidth(113);
        columns.getColumn(1).setMaxWidth(142);
        columns.getColumn(1).setCellRenderer(new DifficultyRenderer());
        columns.getColumn(2).setPreferredWidth(235);
        columns.getColumn(2).setMinWidth(120);
        columns.getColumn(ACTIONS).setMinWidth(106);
        columns.getColumn(ACTIONS).setMaxWidth(106);
        columns.getColumn(ACTIONS).setCellRenderer(new RowActions());
        columns.getColumn(ACTIONS).setCellEditor(new RowActionEditor(edit, delete));
        table.setDefaultRenderer(Object.class, new TextRenderer());
        table.setDefaultRenderer(String.class, new TextRenderer());

        table.key(KeyEvent.VK_ENTER, "editQuestion", edit);
        table.key(KeyEvent.VK_DELETE, "deleteQuestion", delete);
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent event) {
                table.hover(table.rowAtPoint(event.getPoint()));
                int column = table.columnAtPoint(event.getPoint());
                table.setCursor(column == ACTIONS ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                        : Cursor.getDefaultCursor());
            }

            @Override public void mouseExited(MouseEvent event) { table.hover(-1); }

            @Override public void mouseClicked(MouseEvent event) {
                int row = table.rowAtPoint(event.getPoint());
                if (row >= 0 && table.columnAtPoint(event.getPoint()) != ACTIONS && event.getClickCount() == 2) {
                    edit.accept(model.entries.get(table.convertRowIndexToModel(row)));
                }
            }
        };
        table.addMouseListener(mouse);
        table.addMouseMotionListener(mouse);
    }

    private void present(Catalog catalog) {
        if (table.isEditing()) {
            table.getCellEditor().cancelCellEditing();
        }
        model.entries = catalog.questions();
        model.fireTableDataChanged();
        table.hover(-1);
        Map<Difficulty, Integer> counts = catalog.counts();
        int count = counts.values().stream().mapToInt(Integer::intValue).sum();
        total.setText(Integer.toString(count));
        easy.setText(Integer.toString(counts.getOrDefault(Difficulty.EASY, 0)));
        medium.setText(Integer.toString(counts.getOrDefault(Difficulty.MEDIUM, 0)));
        hard.setText(Integer.toString(counts.getOrDefault(Difficulty.HARD, 0)));
        results.setText("Showing " + model.entries.size() + " of " + count + (count == 1 ? " question" : " questions"));
        table.emptyTitle = count == 0 ? "The question bank is empty" : "No matching questions";
        table.emptyNote = count == 0 ? "Add a question to get started." : "Try another search or difficulty.";
        table.repaint();
    }

    private final class QuestionTable extends JTable {
        private int hovered = -1;
        private String emptyTitle = "";
        private String emptyNote = "";

        QuestionTable() {
            super(model);
        }

        void hover(int row) {
            if (row != hovered) {
                hovered = row;
                repaint();
            }
        }

        Color rowColor(int row, boolean selected) {
            return selected ? ROW_SELECTED : row == hovered ? ROW_HOVER : row % 2 == 0 ? ROW_EVEN : ROW_ODD;
        }

        void key(int key, String name, Consumer<Entry> callback) {
            getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(key, 0), name);
            getActionMap().put(name, new AbstractAction() {
                @Override public void actionPerformed(ActionEvent event) {
                    if (getSelectedRow() >= 0) {
                        callback.accept(model.entries.get(convertRowIndexToModel(getSelectedRow())));
                    }
                }
            });
        }

        @Override public String getToolTipText(MouseEvent event) {
            int row = rowAtPoint(event.getPoint());
            int column = columnAtPoint(event.getPoint());
            if (row >= 0 && column >= 0) {
                Rectangle cell = getCellRect(row, column, true);
                if (column == ACTIONS) {
                    return event.getX() < cell.getCenterX() ? "Edit question (Enter)" : "Delete question (Delete)";
                }
                Object value = getValueAt(row, column);
                if (value instanceof String text && (text.contains("\n")
                        || getFontMetrics(getFont()).stringWidth(text) > cell.width - 30)) {
                    return "<html><body style='width:320px'>" + text.replace("&", "&amp;").replace("<", "&lt;")
                            .replace(">", "&gt;").replace("\n", "<br>") + "</body></html>";
                }
            }
            return null;
        }

        @Override public JToolTip createToolTip() {
            JToolTip tooltip = super.createToolTip();
            tooltip.setFont(font(Font.PLAIN, 13));
            tooltip.setForeground(TEXT);
            tooltip.setBackground(RAISED);
            tooltip.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(OUTLINE),
                    BorderFactory.createEmptyBorder(6, 8, 6, 8)));
            return tooltip;
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (getRowCount() > 0 || getWidth() == 0) {
                return;
            }
            Graphics2D g = graphics(graphics);
            int center = getWidth() / 2;
            int top = Math.max(10, (getHeight() - 83) / 2);
            icon(Symbol.SEARCH, 25, GOLD).paintIcon(this, g, center - 12, top);
            g.setFont(font(Font.BOLD, 17));
            g.setColor(TEXT);
            g.drawString(emptyTitle, center - g.getFontMetrics().stringWidth(emptyTitle) / 2, top + 49);
            g.setFont(font(Font.PLAIN, 14));
            g.setColor(MUTED);
            g.drawString(emptyNote, center - g.getFontMetrics().stringWidth(emptyNote) / 2, top + 71);
            g.dispose();
        }
    }

    private static final class CatalogModel extends AbstractTableModel {
        private final String[] headings = {"Question", "Difficulty", "Correct Answer", "Actions"};
        private List<Entry> entries = List.of();

        @Override public int getRowCount() { return entries.size(); }
        @Override public int getColumnCount() { return headings.length; }
        @Override public String getColumnName(int column) { return headings[column]; }
        @Override public boolean isCellEditable(int row, int column) { return column == ACTIONS; }

        @Override public Class<?> getColumnClass(int column) {
            return switch (column) {
                case 1 -> Difficulty.class;
                case ACTIONS -> Entry.class;
                default -> String.class;
            };
        }

        @Override public Object getValueAt(int row, int column) {
            Entry entry = entries.get(row);
            var question = entry.question();
            return switch (column) {
                case 0 -> question.getPrompt();
                case 1 -> question.getDifficulty();
                case 2 -> question.getChoices().get(question.getCorrectChoice());
                case ACTIONS -> entry;
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }

    private static class TextRenderer extends DefaultTableCellRenderer {
        TextRenderer() {
            putClientProperty("html.disable", true);
        }

        @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                                 boolean focused, int row, int column) {
            super.getTableCellRendererComponent(table, value.toString().replace('\n', ' ').replace('\r', ' '),
                    selected, focused, row, column);
            setBackground(((QuestionTable) table).rowColor(row, selected));
            setForeground(column == 0 ? TEXT : MUTED);
            setFont(font(Font.PLAIN, column == 0 ? 14 : 13));
            setBorder(BorderFactory.createEmptyBorder(0, column == 0 ? 16 : 13, 0, 12));
            return this;
        }
    }

    private static final class HeaderRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                                 boolean focused, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focused, row, column);
            setBackground(RAISED);
            setForeground(MUTED);
            setFont(font(Font.BOLD, 13));
            setBorder(BorderFactory.createEmptyBorder(0, column == 0 ? 16 : 13, 0, 10));
            setHorizontalAlignment(column == ACTIONS ? CENTER : LEFT);
            setHorizontalTextPosition(LEFT);
            setIconTextGap(5);
            var keys = table.getRowSorter().getSortKeys();
            setIcon(keys.isEmpty() || keys.get(0).getColumn() != column ? null
                    : icon(keys.get(0).getSortOrder() == SortOrder.ASCENDING ? Symbol.SORT_UP
                            : Symbol.SORT_DOWN, 14, GOLD));
            return this;
        }
    }

    private static final class DifficultyRenderer extends DefaultTableCellRenderer {
        private Color rowColor;

        @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                                 boolean focused, int row, int column) {
            Difficulty difficulty = (Difficulty) value;
            super.getTableCellRendererComponent(table, difficulty.getDisplayName(), selected, focused, row, column);
            rowColor = ((QuestionTable) table).rowColor(row, selected);
            setForeground(switch (difficulty) {
                case EASY -> GREEN;
                case MEDIUM -> AMBER;
                case HARD -> RED;
            });
            setFont(font(Font.BOLD, 12));
            setBorder(BorderFactory.createEmptyBorder(0, 33, 0, 0));
            return this;
        }

        @Override public boolean isOpaque() { return false; }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = graphics(graphics);
            g.setColor(rowColor);
            g.fillRect(0, 0, getWidth(), getHeight());
            Color accent = getForeground();
            int midpoint = getHeight() / 2;
            int width = getFontMetrics(getFont()).stringWidth(getText()) + 31;
            g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 29));
            g.fillRoundRect(12, midpoint - 12, width, 24, 24, 24);
            g.setColor(accent);
            g.fillOval(22, midpoint - 2, 5, 5);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class RowActions extends JPanel implements TableCellRenderer {
        RowActions() {
            super(new GridBagLayout());
            add(actionButton(Symbol.EDIT, "Edit question", () -> {}));
            add(actionButton(Symbol.DELETE, "Delete question", () -> {}));
        }

        @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                                 boolean focused, int row, int column) {
            setBackground(((QuestionTable) table).rowColor(row, selected));
            return this;
        }
    }

    private static final class RowActionEditor extends AbstractCellEditor implements TableCellEditor {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private Entry entry;

        RowActionEditor(Consumer<Entry> edit, Consumer<Entry> delete) {
            panel.add(actionButton(Symbol.EDIT, "Edit question", () -> apply(edit)));
            panel.add(actionButton(Symbol.DELETE, "Delete question", () -> apply(delete)));
        }

        private void apply(Consumer<Entry> action) {
            Entry chosen = entry;
            cancelCellEditing();
            action.accept(chosen);
        }

        @Override public Object getCellEditorValue() { return entry; }

        @Override public Component getTableCellEditorComponent(JTable table, Object value, boolean selected,
                                                               int row, int column) {
            entry = (Entry) value;
            panel.setBackground(((QuestionTable) table).rowColor(row, selected));
            return panel;
        }
    }

    private static JButton actionButton(Symbol symbol, String name, Runnable action) {
        JButton button = button("", symbol, Tone.QUIET, action);
        button.setIcon(icon(symbol, 16, symbol == Symbol.DELETE ? RED : MUTED));
        button.setToolTipText(name);
        button.getAccessibleContext().setAccessibleName(name);
        button.setFocusable(false);
        return button;
    }

    private static final class SearchField extends JTextField {
        SearchField(String text) {
            super(text);
            getAccessibleContext().setAccessibleName("Search questions");
            inputText(this);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(0, 40, 0, 11));
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = graphics(graphics);
            icon(Symbol.SEARCH, 19, MUTED).paintIcon(this, g, 12, (getHeight() - 19) / 2);
            if (getDocument().getLength() == 0) {
                g.setColor(MUTED);
                g.setFont(getFont());
                var fm = g.getFontMetrics();
                g.drawString("Search questions…", 40, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            }
            g.dispose();
        }
    }
}
