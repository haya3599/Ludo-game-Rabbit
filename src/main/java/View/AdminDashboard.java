package View;

import Model.AdminService.Account;
import Model.Difficulty;
import Model.Role;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RadialGradientPaint;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;

import static View.QuestionUi.*;

/** One authorized snapshot. Returning from either management page loads a new one. */
final class AdminDashboard extends JPanel {
    private static final Color LILAC = new Color(198, 170, 255);
    private static final Color HONEY = new Color(255, 212, 127);
    private static final Color EDGE = new Color(87, 64, 110);
    private static final Color COPY = new Color(217, 204, 235);
    private final JPanel overview = section("Overview");
    private final JPanel shortcuts = section("Quick access");
    private final JPanel stats = transparent(new GridLayout(1, 0, 12, 0));
    private final JPanel cards = transparent(new GridLayout(1, 0, 18, 0));
    private final JPanel header;
    private final JPanel welcome;
    private final boolean manage;
    private boolean compact;

    AdminDashboard(Account account, Map<Difficulty, Integer> counts, Long activeAdmins, boolean passwordChanged,
                   Runnable questions, Runnable administrators, Runnable changePassword, Runnable logout) {
        super(new GridBagLayout());
        setOpaque(false);
        manage = account.role().permits(Role.SUPER_ADMIN) && administrators != null;
        header = header(changePassword, logout);
        welcome = welcome(account, passwordChanged);
        stats.add(statistic("Total Questions", counts.values().stream().mapToLong(Integer::longValue).sum(),
                Symbol.BOOK, HONEY));
        stats.add(statistic("Easy Questions", counts.get(Difficulty.EASY), Symbol.LEAF, GREEN));
        stats.add(statistic("Medium Questions", counts.get(Difficulty.MEDIUM), Symbol.BOLT, AMBER));
        stats.add(statistic("Hard Questions", counts.get(Difficulty.HARD), Symbol.FLAME, RED));
        if (manage) {
            stats.add(statistic("Active Administrators", activeAdmins, Symbol.USERS, LILAC));
        }
        cards.add(management("Question Management", "Create, edit and export questions for every difficulty.",
                Symbol.BOOK, LILAC, "Open Question Bank", questions, !manage));
        if (manage) {
            cards.add(management("Admin Management", "Add administrators, manage access and reset passwords.",
                    Symbol.SHIELD, HONEY, "Manage Administrators", administrators, false));
        }
        add(header);
        add(welcome);
        add(overview);
        add(stats);
        add(shortcuts);
        add(cards);
        arrange(false);
    }

    @Override protected void paintComponent(Graphics graphics) {
        paintBackdrop(graphics, getWidth(), getHeight());
    }

    @Override public void doLayout() {
        boolean small = getHeight() < 640;
        if (compact != small) {
            arrange(small);
        }
        super.doLayout();
    }

    @Override public Insets getInsets() {
        int x = Math.max(getWidth() < 940 ? 18 : 38, (getWidth() - 1350) / 2);
        int y = Math.max(compact ? 14 : 26, (getHeight() - 840) / 2);
        return new Insets(y, x, y, x);
    }

    private void arrange(boolean small) {
        compact = small;
        overview.setVisible(!small);
        shortcuts.setVisible(!small);
        int gap = small ? 12 : 20;
        row(header, 0, 44, 0, 0);
        row(welcome, 1, small ? 100 : 134, gap, manage ? .41 : .55);
        row(overview, 2, 26, gap, 0);
        row(stats, 3, small ? 88 : 100, 12, manage ? .18 : .25);
        row(shortcuts, 4, 26, gap, 0);
        row(cards, 5, small ? 168 : 184, 12, manage ? .41 : .2);
    }

    private void row(JComponent child, int index, int height, int gap, double weight) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = index;
        c.weightx = 1;
        c.weighty = weight;
        c.fill = GridBagConstraints.BOTH;
        c.insets.top = gap;
        child.setPreferredSize(new Dimension(0, height));
        child.setMinimumSize(child.getPreferredSize());
        ((GridBagLayout) getLayout()).setConstraints(child, c);
    }

    private static JPanel header(Runnable change, Runnable logout) {
        JPanel bar = transparent(new BorderLayout(12, 0));
        JLabel heading = AdminViews.title("Admin Dashboard", 28);
        heading.setForeground(TEXT);
        heading.setIcon(icon(Symbol.CROWN, 33, HONEY));
        heading.setIconTextGap(13);
        bar.add(heading);
        JPanel controls = transparent(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        controls.add(button("Change Password", Symbol.LOCK, Tone.SECONDARY, change));
        controls.add(button("Log Out", Symbol.LOG_OUT, Tone.QUIET, logout));
        bar.add(controls, BorderLayout.EAST);
        return bar;
    }

    private static JPanel section(String title) {
        JPanel row = transparent(new BorderLayout(16, 0));
        row.add(text(title, TEXT, Font.BOLD, 19), BorderLayout.WEST);
        JPanel line = transparent(new GridBagLayout());
        GridBagConstraints stretch = new GridBagConstraints();
        stretch.weightx = 1;
        stretch.fill = GridBagConstraints.HORIZONTAL;
        JLabel rule = new JLabel();
        rule.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, OUTLINE));
        line.add(rule, stretch);
        row.add(line);
        return row;
    }

    private static JPanel welcome(Account account, boolean passwordChanged) {
        JPanel profile = transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
        JPanel badge = rounded(new BorderLayout(), new Color(85, 57, 76), new Color(68, 44, 68),
                new Color(166, 122, 81), 32, false);
        badge.setBorder(BorderFactory.createEmptyBorder(6, 13, 7, 13));
        JLabel role = text(account.role().toString(), HONEY, Font.BOLD, 14);
        role.setIcon(icon(Symbol.SHIELD, 17, HONEY));
        role.setIconTextGap(7);
        badge.add(role);
        profile.add(badge);
        if (passwordChanged) {
            JLabel success = text("Password changed successfully.", GREEN, Font.BOLD, 14);
            success.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 0));
            success.setIcon(icon(Symbol.CHECK, 18, GREEN));
            profile.add(success);
        }
        JTextArea greeting = AdminForms.note("Welcome back, " + account.name() + "!", TEXT, 0, 0);
        greeting.getAccessibleContext().setAccessibleName(greeting.getText());
        JPanel copy = transparent(new BorderLayout(0, 10));
        copy.add(greeting);
        copy.add(profile, BorderLayout.SOUTH);
        RoyalRabbitAvatar mascot = new RoyalRabbitAvatar();
        JPanel hero = new JPanel(new BorderLayout()) {
            private int lastWidth, lastHeight;

            @Override public void doLayout() {
                if (getWidth() != lastWidth || getHeight() != lastHeight) {
                    lastWidth = getWidth();
                    lastHeight = getHeight();
                    int padding = getWidth() < 900 ? 22 : 34;
                    int artWidth = Math.min(300, getWidth() / 5);
                    mascot.setPreferredSize(new Dimension(artWidth, 0));
                    // Keep the actual name as plain text. Wrap long names within the available height.
                    int width = getWidth() - padding - artWidth;
                    int available = getHeight() - profile.getPreferredSize().height - 32;
                    int size = Math.min(38, Math.max(25, getHeight() / 5));
                    do {
                        greeting.setFont(new Font("Georgia", Font.BOLD, size--));
                        greeting.setSize(Math.max(1, width), available);
                    } while (size >= 12 && greeting.getPreferredSize().height > available);
                    int copyHeight = greeting.getPreferredSize().height + 10 + profile.getPreferredSize().height;
                    int inset = Math.max(0, (getHeight() - copyHeight) / 2);
                    setBorder(BorderFactory.createEmptyBorder(0, padding, 0, 0));
                    copy.setBorder(BorderFactory.createEmptyBorder(inset, 0, inset, 0));
                }
                super.doLayout();
            }

            @Override protected void paintComponent(Graphics graphics) {
                paintBanner(graphics, getWidth(), getHeight(), mascot.getWidth() / 2);
            }
        };
        hero.setOpaque(false);
        hero.add(copy);
        hero.add(mascot, BorderLayout.EAST);
        return hero;
    }

    private static void paintBanner(Graphics graphics, int width, int height, int offset) {
        Graphics2D g = graphics(graphics);
        g.setColor(new Color(10, 5, 22, 100));
        g.fillRoundRect(0, 5, width, height - 5, 28, 28);
        var face = new RoundRectangle2D.Float(.5f, .5f, width - 1, height - 6, 28, 28);
        g.setPaint(new GradientPaint(0, 0, new Color(59, 34, 91), width, height, new Color(95, 53, 145)));
        g.fill(face);
        var clip = g.getClip();
        g.clip(face);
        int x = width - offset, y = height / 2;
        g.setPaint(new RadialGradientPaint(x, y, height * 1.5f, new float[]{0, 1},
                new Color[]{new Color(210, 147, 255, 130), new Color(130, 70, 190, 0)}));
        g.fill(face);
        for (int radius : new int[]{height * 2 / 3, height, height * 3 / 2}) {
            g.setColor(new Color(239, 199, 134, 56));
            g.drawOval(x - radius, y - radius, 2 * radius, 2 * radius);
        }
        g.setClip(clip);
        g.setColor(new Color(151, 111, 174));
        g.draw(face);
        g.dispose();
    }

    private static JPanel statistic(String title, long number, Symbol symbol, Color accent) {
        JLabel count = text(Long.toString(number), TEXT, Font.BOLD, 33);
        JLabel label = new JLabel(title) {
            @Override public void doLayout() {
                String value = title.equals("Active Administrators") && getWidth() < 145 ? "Active Admins" : title;
                if (!value.equals(getText())) setText(value);
                int size = getWidth() < 125 ? 12 : 14;
                if (getFont().getSize() != size) setFont(font(Font.PLAIN, size));
                super.doLayout();
            }
        };
        label.setForeground(COPY);
        label.setFont(font(Font.PLAIN, 14));
        label.getAccessibleContext().setAccessibleName(title);
        label.setLabelFor(count);
        count.getAccessibleContext().setAccessibleName(title + ", " + number);
        JPanel top = transparent(new BorderLayout(4, 0));
        top.add(count);
        top.add(tile(symbol, accent, 37), BorderLayout.EAST);
        JPanel card = rounded(new GridBagLayout(), new Color(54, 39, 74), SURFACE, EDGE, 20, true);
        card.setBorder(BorderFactory.createEmptyBorder(6, 12, 11, 12));
        JPanel content = transparent(new BorderLayout(0, 6));
        content.add(top);
        content.add(label, BorderLayout.SOUTH);
        content.setMinimumSize(new Dimension(0, 65));
        card.add(content, stretch());
        return card;
    }

    private static GridBagConstraints stretch() {
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.gridx = 0;
        return c;
    }

    private static JPanel tile(Symbol symbol, Color color, int size) {
        JPanel holder = transparent(new GridBagLayout());
        Color tint = new Color(color.getRed(), color.getGreen(), color.getBlue(), 30);
        JPanel tile = rounded(new GridBagLayout(), tint, tint, null, size / 3, false);
        tile.setPreferredSize(new Dimension(size, size));
        tile.add(new JLabel(icon(symbol, size * 3 / 5, color)));
        holder.add(tile);
        return holder;
    }

    private static JPanel management(String title, String copy, Symbol symbol, Color accent,
                                     String action, Runnable open, boolean wide) {
        JButton button = button(action, Symbol.ARROW_RIGHT, Tone.GOLD, open);
        button.setHorizontalTextPosition(SwingConstants.LEFT);
        button.setIconTextGap(12);
        button.getAccessibleContext().setAccessibleDescription(copy);
        JPanel card = rounded(new GridBagLayout(), new Color(61, 42, 86), new Color(39, 27, 57),
                EDGE, 24, true);
        card.setBorder(new EmptyBorder(8, 22, 13, 22) {
            @Override public void paintBorder(Component c, Graphics graphics, int x, int y, int w, int h) {
                if (!button.hasFocus() && !button.getModel().isRollover()) return;
                Graphics2D g = graphics(graphics);
                g.setColor(button.hasFocus() ? HONEY : accent);
                g.setStroke(new BasicStroke(button.hasFocus() ? 2f : 1f));
                g.drawRoundRect(x + 1, y + 1, w - 3, h - 7, 24, 24);
                g.dispose();
            }
        });
        JPanel heading = transparent(new BorderLayout(13, 0));
        heading.add(tile(symbol, accent, 46), BorderLayout.WEST);
        heading.add(text(title, TEXT, Font.BOLD, 21));
        JTextArea description = AdminForms.note(copy, COPY, 2, 0);
        description.setFont(font(Font.PLAIN, 15));
        // Wrapped text can otherwise report its previous, single-line minimum during a resize.
        int lineHeight = description.getFontMetrics(description.getFont()).getHeight();
        description.setMinimumSize(new Dimension(0, 2 * lineHeight));
        description.setPreferredSize(description.getMinimumSize());
        GridBagConstraints text = stretch();
        text.anchor = GridBagConstraints.LINE_START;
        card.add(heading, text);
        text.insets.top = 9;
        card.add(description, text);
        GridBagConstraints actionPosition = new GridBagConstraints();
        actionPosition.anchor = GridBagConstraints.LINE_START;
        actionPosition.gridx = wide ? 1 : 0;
        actionPosition.gridy = wide ? 0 : 2;
        actionPosition.gridheight = wide ? 2 : 1;
        actionPosition.insets = wide ? new Insets(0, 18, 0, 0) : new Insets(10, 0, 0, 0);
        card.add(button, actionPosition);
        button.getModel().addChangeListener(event -> card.repaint());
        button.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) { card.repaint(); }
            @Override public void focusLost(FocusEvent event) { card.repaint(); }
        });
        return card;
    }
}
