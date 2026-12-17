package View;

import Model.GameHistoryEntry;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Image;
import java.net.URL;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Presents a snapshot of the completed games loaded when the screen opens. */
public final class GameHistoryScreen extends JPanel {
    private static final Color PURPLE = new Color(27, 12, 49);
    private static final Color PANEL_PURPLE = new Color(43, 22, 65);
    private static final Color ALTERNATE_PURPLE = new Color(51, 29, 75);
    private static final Color GOLD = new Color(236, 187, 91);
    private static final Color CREAM = new Color(255, 248, 235);
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss", Locale.ROOT);
    private static final String[] COLUMNS = {
            "Date and time", "Difficulty", "1st place", "2nd place", "3rd place", "4th place", "Duration"
    };

    private final JPanel content = new JPanel(new BorderLayout());
    private final JLabel status = new JLabel("Loading game history…", JLabel.CENTER);

    public GameHistoryScreen(Runnable onBack) {
        setLayout(new BorderLayout(0, 16));
        setBackground(PURPLE);
        setBorder(new EmptyBorder(22, 32, 24, 32));

        JLabel title = new JLabel("Game History");
        title.setFont(new Font("Georgia", Font.BOLD, 32));
        title.setForeground(GOLD);
        URL rabbit = GameHistoryScreen.class.getResource("/rabbit_logo.png");
        if (rabbit != null) {
            Image logo = new ImageIcon(rabbit).getImage().getScaledInstance(-1, 36, Image.SCALE_SMOOTH);
            title.setIcon(new ImageIcon(logo));
            title.setIconTextGap(12);
        }
        JButton back = new HomeScreen.RoyalButton("Back to Home");
        back.setPreferredSize(new Dimension(136, 42));
        back.addActionListener(event -> onBack.run());

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(title, BorderLayout.CENTER);
        header.add(back, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        content.setBackground(PANEL_PURPLE);
        content.setBorder(BorderFactory.createLineBorder(GOLD, 1, true));
        status.setForeground(CREAM);
        status.setFont(new Font("SansSerif", Font.PLAIN, 16));
        content.add(status, BorderLayout.CENTER);
        add(content, BorderLayout.CENTER);
    }

    public void showHistory(List<GameHistoryEntry> games) {
        if (games.isEmpty()) {
            status.setText("No completed games yet.");
            return;
        }

        DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        for (GameHistoryEntry game : games) {
            Object[] row = {DATE_TIME.format(game.timestamp()), game.difficulty().getDisplayName(),
                    "", "", "", "", formatDuration(game.durationSeconds())};
            for (int place = 0; place < game.rankings().size(); place++) {
                row[place + 2] = game.rankings().get(place);
            }
            model.addRow(row);
        }

        JTable table = new JTable(model) {
            @Override
            public Component prepareRenderer(TableCellRenderer renderer, int row, int column) {
                Component cell = super.prepareRenderer(renderer, row, column);
                if (!isCellSelected(row, column)) {
                    cell.setBackground(row % 2 == 0 ? PANEL_PURPLE : ALTERNATE_PURPLE);
                }
                return cell;
            }
        };
        table.getAccessibleContext().setAccessibleName("Completed games");
        table.setBackground(PANEL_PURPLE);
        table.setForeground(CREAM);
        table.setSelectionBackground(new Color(82, 52, 112));
        table.setSelectionForeground(CREAM);
        table.setGridColor(new Color(82, 52, 112));
        table.setRowHeight(32);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.getTableHeader().setBackground(PURPLE);
        table.getTableHeader().setForeground(GOLD);
        table.getTableHeader().setReorderingAllowed(false);
        sizeColumns(table);

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBackground(PANEL_PURPLE);
        scroll.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(GOLD),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createEmptyBorder(2, 2, 2, 2),
                        BorderFactory.createLineBorder(GOLD))));
        scroll.getViewport().setBackground(PANEL_PURPLE);
        content.setBorder(null);
        content.remove(status);
        content.add(scroll, BorderLayout.CENTER);
        content.revalidate();
        content.repaint();
    }

    public void showReadError() {
        status.setText("Game history could not be loaded.");
    }

    private static void sizeColumns(JTable table) {
        FontMetrics cells = table.getFontMetrics(table.getFont());
        FontMetrics headings = table.getTableHeader().getFontMetrics(table.getTableHeader().getFont());
        for (int column = 0; column < table.getColumnCount(); column++) {
            int width = Math.max(76, headings.stringWidth(table.getColumnName(column)) + 24);
            for (int row = 0; row < table.getRowCount(); row++) {
                width = Math.max(width, cells.stringWidth(table.getValueAt(row, column).toString()) + 24);
            }
            table.getColumnModel().getColumn(column).setPreferredWidth(width);
        }
    }

    private static String formatDuration(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }
}
