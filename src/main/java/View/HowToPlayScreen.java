package View;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.EnumMap;

import static View.TutorialScreen.transparent;

/** Royal guide. Navigation stays local to the view until Home or Practice is selected. */
public final class HowToPlayScreen extends JPanel {
    private static final Color PURPLE = new Color(27, 12, 49);
    private static final Color GOLD = new Color(255, 215, 138);
    private static final GuideTopic[] TOPICS = GuideTopic.values();
    private final EnumMap<GuideTopic, JButton> sidebar = new EnumMap<>(GuideTopic.class);
    private final JLabel title = new JLabel();
    private final JLabel position = TutorialScreen.label("", 15, GOLD);
    private final JScrollPane reading = new JScrollPane(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    private final JButton more = TutorialScreen.button("Special rules  +", false);
    private final JButton previous = TutorialScreen.button("Previous", false);
    private final JButton next = TutorialScreen.button("Next", true);
    private GuideTopic current;
    private GuideLesson page;

    public HowToPlayScreen(Runnable onBack) {
        this(onBack, null);
    }

    public HowToPlayScreen(Runnable onBack, Runnable onPractice) {
        super(new BorderLayout(16, 10));
        setBackground(PURPLE);
        setBorder(new EmptyBorder(12, 18, 14, 18));
        JLabel heading = new JLabel("How to Play");
        heading.setFont(new Font("Georgia", Font.BOLD, 32));
        heading.setForeground(GOLD);
        Image logo = new ImageIcon(getClass().getResource("/rabbit_logo.png")).getImage();
        heading.setIcon(new ImageIcon(logo.getScaledInstance(50, -1, Image.SCALE_SMOOTH)));
        heading.setIconTextGap(12);
        JButton back = new HomeScreen.RoyalButton("Back to Home");
        back.setPreferredSize(new Dimension(146, 44));
        back.addActionListener(event -> leave(onBack));
        JPanel header = transparent(new BorderLayout());
        header.add(heading);
        JPanel actions = transparent(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        if (onPractice != null) {
            JButton practice = TutorialScreen.button("Start Tutorial", true);
            practice.setPreferredSize(new Dimension(174, 44));
            practice.addActionListener(event -> leave(onPractice));
            actions.add(practice);
        }
        actions.add(back);
        header.add(actions, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JPanel menu = transparent(new GridLayout(TOPICS.length, 1, 0, 5));
        menu.setPreferredSize(new Dimension(224, 0));
        ButtonGroup group = new ButtonGroup();
        for (GuideTopic topic : TOPICS) {
            JButton item = new TopicButton(topic);
            item.addActionListener(event -> open(topic));
            sidebar.put(topic, item);
            group.add(item);
            menu.add(item);
        }
        add(menu, BorderLayout.WEST);

        JPanel lesson = transparent(new BorderLayout(0, 8));
        JPanel top = transparent(new BorderLayout(6, 0));
        title.setForeground(GOLD);
        title.setFont(new Font("Georgia", Font.BOLD, 23));
        top.add(title);
        more.setPreferredSize(new Dimension(178, 44));
        more.addActionListener(event -> {
            boolean expand = !more.isSelected();
            setExpanded(expand);
            page.expand(expand);
        });
        top.add(more, BorderLayout.EAST);
        lesson.add(top, BorderLayout.NORTH);

        reading.setBorder(null);
        reading.getViewport().setBackground(PURPLE);
        reading.getVerticalScrollBar().setUnitIncrement(26);
        lesson.add(reading);

        JPanel footer = transparent(new BorderLayout());
        previous.setPreferredSize(new Dimension(156, 44));
        next.setPreferredSize(previous.getPreferredSize());
        previous.addActionListener(event -> open(TOPICS[current.ordinal() - 1]));
        next.addActionListener(event -> open(TOPICS[current.ordinal() + 1]));
        position.setHorizontalAlignment(SwingConstants.CENTER);
        footer.add(previous, BorderLayout.WEST);
        footer.add(position);
        footer.add(next, BorderLayout.EAST);
        lesson.add(footer, BorderLayout.SOUTH);
        add(lesson);
        open(GuideTopic.OBJECTIVE);
    }

    private void leave(Runnable destination) {
        destination.run();
        open(GuideTopic.OBJECTIVE);
    }

    private void setExpanded(boolean expanded) {
        more.setSelected(expanded);
        more.setText(expanded ? "Hide rules  −" : "Special rules  +");
    }

    private void open(GuideTopic topic) {
        current = topic;
        sidebar.get(topic).setSelected(true);
        title.setText(topic.title);
        position.setText((topic.ordinal() + 1) + "  /  " + TOPICS.length);
        previous.setEnabled(topic.ordinal() > 0);
        next.setEnabled(topic.ordinal() < TOPICS.length - 1);
        setExpanded(false);
        page = new GuideLesson(topic);
        reading.setViewportView(page);
        reading.getViewport().setViewPosition(new Point());
    }

    private static final class TopicButton extends JButton {
        private final String number;

        TopicButton(GuideTopic topic) {
            super(topic.title);
            number = String.format("%02d", topic.ordinal() + 1);
            setModel(new JToggleButton.ToggleButtonModel());
            setHorizontalAlignment(LEFT);
            setBorder(new EmptyBorder(0, 41, 0, 4));
            setOpaque(false);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
            setForeground(TutorialScreen.CREAM);
            addItemListener(event -> setForeground(isSelected() ? PURPLE : TutorialScreen.CREAM));
            getAccessibleContext().setAccessibleDescription(topic.summary);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean hover = getModel().isRollover() || hasFocus();
            int w = getWidth(), h = getHeight();
            Color top = isSelected() ? new Color(255, 232, 166) : new Color(70, 35, 100);
            Color bottom = isSelected() ? new Color(226, 162, 60) : new Color(46, 22, 72);
            g.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
            g.fillRoundRect(1, 1, w - 3, h - 3, 16, 16);
            g.setColor(hover || isSelected() ? GOLD : new Color(114, 76, 129));
            g.drawRoundRect(1, 1, w - 3, h - 3, 16, 16);
            g.setFont(getFont().deriveFont(13f));
            g.setColor(isSelected() ? PURPLE : GOLD);
            g.drawString(number, 12, h / 2 + 5);
            RoyalDialogSupport.focusRing(g, this, isSelected() ? PURPLE : GOLD);
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
