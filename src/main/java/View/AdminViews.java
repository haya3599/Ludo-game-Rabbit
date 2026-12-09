package View;

import Model.AdminService.Account;
import Model.Difficulty;
import Model.QuestionService.Catalog;
import Model.QuestionService.Entry;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Image;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** Royal presentation and table controls shared by the management screens. */
public final class AdminViews {
    static final Color PURPLE = new Color(27, 12, 49);
    static final Color PANEL = new Color(49, 25, 72);
    static final Color GOLD = new Color(236, 187, 91);
    static final Color CREAM = new Color(255, 243, 207);
    static final Color MUTED = new Color(222, 202, 230);
    static final Color OUTLINE = new Color(122, 90, 113);
    static final Font BODY = new Font(Font.SANS_SERIF, Font.PLAIN, 15);

    private AdminViews() {}

    public static JPanel dashboard(Account account, Runnable questions, Runnable administrators,
                                   Runnable changePassword, Runnable logout) {
        JPanel navigation = flow(FlowLayout.RIGHT);
        navigation.add(button("Change Password", false, changePassword));
        navigation.add(button("Log Out", false, logout));
        JPanel screen = page("Admin Dashboard", "Signed in as " + account.name() + "  •  " + account.role(),
                navigation);
        JPanel cards = new JPanel(new GridLayout(0, 2, 18, 18));
        cards.setOpaque(false);
        cards.add(dashboardCard("Question Management",
                "Browse, edit and export the questions used on the board.", "Open Question Bank", questions));
        if (administrators != null) {
            cards.add(dashboardCard("Admin Management",
                    "Invite administrators, control account access and reset passwords.", "Manage Administrators",
                    administrators));
        }
        JPanel content = new JPanel(new BorderLayout());
        content.setOpaque(false);
        content.add(cards, BorderLayout.NORTH);
        screen.add(content, BorderLayout.CENTER);
        return screen;
    }

    public static JPanel questions(Catalog initial, String keyword, Difficulty level,
                                   BiFunction<String, Difficulty, Catalog> search,
                                   Runnable add, Consumer<Entry> edit, Consumer<Entry> delete, Runnable export,
                                   Runnable back, Runnable logout) {
        return new QuestionManagementScreen(initial, keyword, level, search, add, edit, delete, export, back, logout);
    }

    public static JPanel administrators(Account actor, List<Account> accounts, Runnable add, Consumer<Account> toggle,
                                        Consumer<Account> reset, Runnable back, Runnable logout) {
        JPanel screen = page("Admin Management", "Manage the accounts that can edit the question bank.",
                navigation(back, logout));
        JPanel content = transparent(new BorderLayout(0, 14));
        var model = tableModel("Name", "Email", "Role", "Status", "Password");
        for (Account account : accounts) {
            String name = account.name() + (actor.id() == account.id() ? " (you)" : "");
            model.addRow(new Object[]{name, account.email(), account.role(), account.active() ? "Active" : "Inactive",
                    account.mustChangePassword() ? "Change required" : "Set"});
        }
        JTable table = table(model);
        table.getColumnModel().getColumn(1).setPreferredWidth(230);
        content.add(scroll(table), BorderLayout.CENTER);
        JButton toggleButton = button("Activate / Deactivate", false, () -> withSelection(table, accounts, toggle));
        JButton resetButton = button("Reset Password", false, () -> withSelection(table, accounts, reset));
        selectionButtons(table, toggleButton);
        resetButton.setEnabled(false);
        table.getSelectionModel().addListSelectionListener(event -> {
            int row = table.getSelectedRow();
            Account selected = row < 0 ? null : accounts.get(table.convertRowIndexToModel(row));
            toggleButton.setText(selected == null ? "Activate / Deactivate"
                    : selected.active() ? "Deactivate" : "Activate");
            resetButton.setEnabled(selected != null && selected.id() != actor.id());
        });
        content.add(footer(label(accounts.size() + " administrator accounts", MUTED),
                button("Add Administrator", true, add), toggleButton, resetButton), BorderLayout.SOUTH);
        screen.add(content, BorderLayout.CENTER);
        return screen;
    }

    static JPanel page(String title, String description, JComponent navigation) {
        JPanel screen = new JPanel(new BorderLayout(0, 28)) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D background = (Graphics2D) graphics.create();
                background.setPaint(new GradientPaint(0, 0, PANEL, getWidth(), getHeight(), PURPLE));
                background.fillRect(0, 0, getWidth(), getHeight());
                background.dispose();
            }
        };
        screen.setBorder(BorderFactory.createEmptyBorder(28, 36, 30, 36));
        JPanel heading = transparent(new BorderLayout(12, 0));
        heading.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, OUTLINE),
                BorderFactory.createEmptyBorder(0, 0, 18, 0)));
        heading.add(rabbitLogo(52), BorderLayout.WEST);
        JPanel text = transparent(null);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(title(title, 32));
        text.add(Box.createVerticalStrut(4));
        text.add(label(description, MUTED));
        heading.add(text);
        heading.add(navigation, BorderLayout.EAST);
        screen.add(heading, BorderLayout.NORTH);
        return screen;
    }

    static JLabel rabbitLogo(int width) {
        var resource = AdminViews.class.getResource("/rabbit_logo.png");
        if (resource == null) {
            return new JLabel();
        }
        var image = new ImageIcon(resource).getImage().getScaledInstance(width, -1, Image.SCALE_SMOOTH);
        return new JLabel(new ImageIcon(image));
    }

    static JButton button(String text, boolean primary, Runnable action) {
        JButton button = UiKit.button(text, primary ? GOLD : PANEL, primary ? PURPLE : CREAM);
        button.setFont(BODY.deriveFont(Font.BOLD));
        button.setFocusPainted(true);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(primary ? GOLD : OUTLINE, 1, true),
                BorderFactory.createEmptyBorder(9, 14, 9, 14)));
        button.addActionListener(event -> action.run());
        return button;
    }

    static JLabel label(String text, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(BODY);
        label.setForeground(color);
        return label;
    }

    static JLabel title(String text, int size) {
        JLabel label = label(text, GOLD);
        label.setFont(new Font("Georgia", Font.BOLD, size));
        return label;
    }

    static JLabel forField(String text, JComponent field) {
        JLabel label = label(text, CREAM);
        label.setLabelFor(field);
        return label;
    }

    static void field(JComponent field) {
        field.setBackground(CREAM);
        field.setForeground(PURPLE);
        field.setFont(BODY);
        if (field instanceof javax.swing.text.JTextComponent input) {
            input.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(OUTLINE),
                    BorderFactory.createEmptyBorder(7, 9, 7, 9)));
        }
    }

    static JPanel flow(int align) {
        return transparent(new FlowLayout(align, 8, 0));
    }

    private static JPanel navigation(Runnable back, Runnable logout) {
        JPanel buttons = flow(FlowLayout.RIGHT);
        buttons.add(button("Dashboard", false, back));
        buttons.add(button("Log Out", false, logout));
        return buttons;
    }

    private static JPanel dashboardCard(String heading, String description, String action, Runnable open) {
        JPanel card = new JPanel(new BorderLayout(0, 24));
        panelStyle(card);
        JPanel content = transparent(new BorderLayout(0, 8));
        content.add(title(heading, 24), BorderLayout.NORTH);
        JLabel copy = label("<html>" + description + "</html>", CREAM);
        content.add(copy, BorderLayout.CENTER);
        card.add(content, BorderLayout.CENTER);
        JPanel controls = flow(FlowLayout.LEFT);
        controls.add(button(action, true, open));
        card.add(controls, BorderLayout.SOUTH);
        return card;
    }

    static void panelStyle(JPanel panel) {
        panel.setBackground(PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(OUTLINE, 1, true),
                BorderFactory.createEmptyBorder(24, 26, 24, 26)));
    }

    private static JPanel footer(JLabel status, JButton... buttons) {
        JPanel footer = transparent(new BorderLayout(12, 0));
        footer.add(status, BorderLayout.WEST);
        JPanel controls = flow(FlowLayout.RIGHT);
        for (JButton button : buttons) {
            controls.add(button);
        }
        footer.add(controls, BorderLayout.EAST);
        return footer;
    }

    private static JPanel transparent(java.awt.LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    private static DefaultTableModel tableModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    private static JTable table(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(BODY);
        table.setBackground(PANEL);
        table.setForeground(CREAM);
        table.setSelectionBackground(GOLD);
        table.setSelectionForeground(PURPLE);
        table.setRowHeight(39);
        table.setShowVerticalLines(false);
        table.setGridColor(OUTLINE);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getTableHeader().setBackground(PURPLE);
        table.getTableHeader().setForeground(GOLD);
        table.getTableHeader().setFont(BODY.deriveFont(Font.BOLD));
        table.getTableHeader().setPreferredSize(new Dimension(0, 35));
        var renderer = new DefaultTableCellRenderer();
        renderer.putClientProperty("html.disable", true);
        table.setDefaultRenderer(Object.class, renderer);
        return table;
    }

    private static JScrollPane scroll(JTable table) {
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(OUTLINE));
        return scroll;
    }

    private static void selectionButtons(JTable table, JButton... buttons) {
        for (JButton button : buttons) {
            button.setEnabled(false);
        }
        table.getSelectionModel().addListSelectionListener(event -> {
            for (JButton button : buttons) {
                button.setEnabled(table.getSelectedRow() >= 0);
            }
        });
    }

    private static <T> void withSelection(JTable table, List<T> rows, Consumer<T> action) {
        int selection = table.getSelectedRow();
        if (selection >= 0) {
            action.accept(rows.get(table.convertRowIndexToModel(selection)));
        }
    }
}
