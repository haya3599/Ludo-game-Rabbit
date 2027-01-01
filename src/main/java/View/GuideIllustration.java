package View;

import Model.Avatar;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.Path2D;

/** Small board examples for the illustrated lessons. */
final class GuideIllustration implements Icon {
    private static final Color GOLD = new Color(255, 211, 125);
    private static final Color RED = new Color(209, 52, 73);
    private static final Color BLUE = new Color(47, 112, 201);
    private static final Color GREEN = new Color(29, 142, 105);
    private DiceFacePanel face;
    enum Art {
        SETUP, DICE, MOVE, BLOCK, SURPRISE, LEVEL, AI, WIN,
        EASY, MEDIUM, HARD, EXIT, ZERO, PATH, FOUR, ROLL, EXTRA, PASS, BACK,
        CAPTURE, SAFE, PAIR, SPLIT, GREEN_Q, YELLOW_Q, RED_Q, RIGHT, WRONG, CHAIN,
        HOME, CASTLE, SKIP, BONUS, RIVALS, THINK, WAIT, FIRST, LAST, PICK, START, FINISH
    }
    private final Art topic;
    private final int width;

    GuideIllustration(Art topic, int width) {
        this.topic = topic;
        this.width = width;
    }

    public int getIconWidth() { return width; }
    public int getIconHeight() { return width / 2; }

    @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.translate(x, y);
        g.scale(width / 160.0, width / 160.0);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (topic) {
            case EASY -> die(g, 80, 4);
            case MEDIUM, HARD, ZERO, BONUS -> {
                die(g, 46, topic == Art.ZERO ? 6 : 4);
                int value = switch (topic) {
                    case MEDIUM -> 3;
                    case ZERO -> 1;
                    default -> 6;
                };
                die(g, 114, value);
                g.setColor(topic == Art.MEDIUM ? GOLD : new Color(196, 140, 255));
                g.setStroke(new BasicStroke(3));
                g.drawRoundRect(89, 15, 50, 50, 17, 17);
            }
            case EXIT, EXTRA, ROLL -> {
                die(g, 38, topic == Art.ROLL ? 1 : 6);
                arrow(g, 70, 89, GOLD);
                if (topic == Art.EXIT) tile(g, 122, RED, "#");
                else if (topic == Art.EXTRA) symbol(g, "↻", 124, 40, 46, GOLD);
                else die(g, 122, 6);
            }
            case PATH, PICK, BACK, SAFE, START, FINISH -> {
                String[] marks = switch (topic) {
                    case SAFE -> new String[]{"★", "#", "!"};
                    case START -> new String[]{"#", "→", "↱"};
                    case BACK -> new String[]{"3", "2", "1"};
                    case FINISH -> new String[]{"1", "2", "♛"};
                    default -> new String[]{"", "→", ""};
                };
                for (int i = 0; i < 3; i++) tile(g, 34 + i * 46, i == 1 ? BLUE : RED, marks[i]);
                if (topic == Art.PATH || topic == Art.PICK) pawn(g, 34, 40, Color.WHITE, 1);
                if (topic == Art.PICK) {
                    g.setStroke(new BasicStroke(3));
                    g.setColor(GOLD);
                    g.drawOval(7, 13, 54, 54);
                    pawn(g, 126, 40, Color.WHITE, 1);
                }
                if (topic == Art.BACK) {
                    g.translate(160, 52);
                    g.scale(-1, .8);
                    g.translate(0, -19);
                    arrow(g, 28, 132, GOLD);
                }
            }
            case FOUR, CASTLE -> {
                g.setColor(RED);
                g.fillRoundRect(47, 7, 66, 66, 18, 18);
                for (int i = 0; i < (topic == Art.FOUR ? 4 : 1); i++)
                    pawn(g, 65 + 30 * (i % 2), 25 + 30 * (i / 2), Color.WHITE, .82);
                if (topic == Art.CASTLE) arrow(g, 15, 43, GOLD);
            }
            case CAPTURE, PAIR, SPLIT -> {
                tile(g, 39, new Color(250, 227, 182), "");
                tile(g, 121, new Color(250, 227, 182), "");
                pawn(g, 39, 40, topic == Art.CAPTURE ? RED : BLUE, 1);
                if (topic == Art.SPLIT) pawn(g, 52, 44, BLUE, .82);
                arrow(g, 66, 94, GOLD);
                if (topic != Art.SPLIT) pawn(g, 121, 40, BLUE, 1);
                if (topic == Art.PAIR) pawn(g, 134, 44, BLUE, .82);
            }
            case GREEN_Q, YELLOW_Q, RED_Q -> {
                int steps = topic == Art.GREEN_Q ? 1 : topic == Art.YELLOW_Q ? 2 : 3;
                tile(g, 44, steps == 1 ? GREEN : steps == 2 ? GOLD : RED, "?");
                symbol(g, "±" + steps, 111, 40, 35, GOLD);
            }
            case RIGHT, WRONG, CHAIN -> {
                tile(g, 40, topic == Art.WRONG ? RED : GREEN, topic == Art.CHAIN ? "?" : topic == Art.RIGHT ? "✓" : "×");
                symbol(g, topic == Art.WRONG ? "←" : "→", 80, 40, 28, GOLD);
                if (topic == Art.CHAIN) tile(g, 120, RED, "!");
                else pawn(g, 121, 40, GOLD, 1.5);
            }
            case HOME, FIRST, LAST -> {
                rabbit(g, Avatar.KING, 46, 64);
                symbol(g, topic == Art.HOME ? "♛" : topic == Art.FIRST ? "1st" : "Last", 115, 40, 30, GOLD);
            }
            case PASS, SKIP, WAIT, THINK, RIVALS -> {
                rabbit(g, Avatar.NINJA, 42, 62);
                if (topic == Art.RIVALS) rabbit(g, Avatar.WIZARD, 118, 62);
                else symbol(g, switch (topic) {
                    case THINK -> "?";
                    case WAIT -> "•••";
                    case SKIP -> "⊘";
                    default -> "→";
                }, 114, 40, 38, GOLD);
            }
            case SETUP -> {
                rabbit(g, Avatar.KING, 45, 64);
                rabbit(g, Avatar.PRINCESS, 115, 64);
            }
            case DICE -> {
                for (int i = 0; i < 3; i++) die(g, 30 + i * 50, 6);
                g.setColor(RED);
                g.setStroke(new BasicStroke(5));
                g.drawLine(110, 20, 150, 60);
                g.drawLine(110, 60, 150, 20);
            }
            case MOVE -> {
                for (int i = 0; i < 3; i++) tile(g, 34 + 46 * i, RED, i == 2 ? "♛" : "");
                pawn(g, 34, 40, Color.WHITE, 1);
                arrow(g, 60, 100, Color.WHITE);
            }
            case BLOCK -> {
                for (int i = 0; i < 3; i++) tile(g, 34 + 46 * i, new Color(250, 227, 182), "");
                pawn(g, 34, 40, RED, 1);
                g.setColor(new Color(87, 40, 74));
                g.fillOval(75, 35, 10, 10);
                pawn(g, 119, 39, BLUE, .81);
                pawn(g, 133, 43, BLUE, .81);
            }
            case SURPRISE -> {
                tile(g, 28, new Color(121, 61, 162), "!");
                die(g, 77, 5);
                symbol(g, "−3", 132, 40, 27, GOLD);
            }
            case LEVEL -> {
                die(g, 29, 4);
                die(g, 82, 3);
                symbol(g, "→8", 135, 40, 24, GOLD);
            }
            case AI -> {
                rabbit(g, Avatar.PRINCESS, 32, 50);
                rabbit(g, Avatar.NINJA, 128, 50);
                rabbit(g, Avatar.WIZARD, 80, 68);
            }
            case WIN -> {
                for (int i = 0; i < 3; i++) {
                    int rank = new int[]{2, 1, 3}[i];
                    int top = 24 + rank * 9;
                    g.setColor(rank == 1 ? GOLD : rank == 2 ? new Color(220, 218, 236) : new Color(230, 157, 100));
                    g.fillRoundRect(19 + i * 42, top, 38, 76 - top, 7, 7);
                    symbol(g, Integer.toString(rank), 38 + i * 42, top + 12, 18, TutorialScreen.INK);
                }
                symbol(g, "♛", 80, 16, 30, GOLD);
            }
        }
        g.dispose();
    }

    private void rabbit(Graphics2D g, Avatar avatar, int center, int size) {
        Image image = RabbitIcons.icon(avatar, size * 2).getImage();
        Graphics2D portrait = (Graphics2D) g.create();
        portrait.clip(new java.awt.geom.Ellipse2D.Double(center - size / 2, 40 - size / 2, size, size));
        portrait.drawImage(image, center - size / 2, 40 - size / 2, size, size, null);
        portrait.dispose();
    }

    private void die(Graphics2D g, int center, int value) {
        if (face == null) {
            face = new DiceFacePanel();
            face.setSize(54, 54);
        }
        face.setValue(value);
        Graphics copy = g.create(center - 27, 13, 54, 54);
        // This die is an icon renderer without a window or its own Swing back buffer.
        face.paintComponent(copy);
        copy.dispose();
    }

    private static void tile(Graphics2D g, int center, Color color, String mark) {
        g.setColor(color);
        g.fillRoundRect(center - 21, 19, 42, 42, 9, 9);
        g.setColor(GOLD);
        g.drawRoundRect(center - 21, 19, 42, 42, 9, 9);
        symbol(g, mark, center, 40, 27, color.getGreen() > 180 ? TutorialScreen.INK : Color.WHITE);
    }

    private static void symbol(Graphics2D g, String text, int x, int y, int size, Color color) {
        g.setFont(new Font(Font.DIALOG, Font.BOLD, size));
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, x - fm.stringWidth(text) / 2, y + (fm.getAscent() - fm.getDescent()) / 2);
    }

    private static void arrow(Graphics2D g, int from, int to, Color color) {
        g.setColor(color);
        g.drawLine(from, 40, to, 40);
        g.drawLine(to - 6, 34, to, 40);
        g.drawLine(to - 6, 46, to, 40);
    }

    private static void pawn(Graphics2D g, int x, int y, Color color, double scale) {
        Graphics2D p = (Graphics2D) g.create();
        p.translate(x, y);
        p.scale(scale, scale);
        Path2D shape = new Path2D.Double();
        shape.moveTo(-5, -4);
        shape.curveTo(-4, 5, -14, 9, -12, 13);
        shape.quadTo(0, 18, 12, 13);
        shape.curveTo(14, 9, 4, 5, 5, -4);
        shape.closePath();
        p.setPaint(new GradientPaint(-9, 0, color.brighter(), 10, 0, color.darker()));
        p.fill(shape);
        p.fillOval(-8, -16, 16, 16);
        p.setColor(new Color(70, 28, 66));
        p.draw(shape);
        p.drawOval(-8, -16, 16, 16);
        p.dispose();
    }
}
