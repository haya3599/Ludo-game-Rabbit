package View;

import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class HowToPlayScreenTest {
    @Test
    void everyLessonHasAnIllustrationAndFitsAtDifferentSizes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var guide = new HowToPlayScreen(() -> {}, () -> {});
            for (var size : new Dimension[]{new Dimension(760, 520), new Dimension(1000, 690),
                    new Dimension(1366, 768)}) {
                guide.setSize(size);
                for (GuideTopic topic : GuideTopic.values()) {
                    layout(guide);
                    JButton card = button(guide, topic.title);
                    assertEquals(topic.summary, card.getAccessibleContext().getAccessibleDescription());
                    assertTrue(card.getWidth() >= 200 && card.getHeight() >= 34);
                    card.doClick(0);
                    layout(guide);
                    var examples = children(guide).filter(JLabel.class::isInstance)
                            .map(JLabel.class::cast).filter(l -> l.getIcon() instanceof GuideIllustration).toList();
                    assertEquals(6, examples.size());
                    for (JLabel example : examples) {
                        assertTrue(example.getHeight() >= example.getIcon().getIconHeight());
                        assertTrue(example.getWidth() >= example.getIcon().getIconWidth());
                    }
                    JScrollPane reading = children(guide).filter(JScrollPane.class::isInstance)
                            .map(JScrollPane.class::cast).findFirst().orElseThrow();
                    GuideLesson page = (GuideLesson) reading.getViewport().getView();
                    assertTrue(page.getWidth() <= reading.getViewport().getExtentSize().width);
                    JEditorPane details = children(page).filter(JEditorPane.class::isInstance)
                            .map(JEditorPane.class::cast).findFirst().orElseThrow();
                    assertFalse(details.isVisible());
                    button(guide, "Special rules  +").doClick(0);
                    layout(guide);
                    layout(guide);
                    assertTrue(details.isVisible());
                    assertFalse(details.isEditable());
                    assertTrue(page.getHeight() >= details.getY() + details.getHeight());
                    button(guide, "Hide rules  −").doClick(0);
                    assertFalse(details.isVisible());
                    assertTrue(card.isSelected());
                }
            }
        });
    }

    @Test
    void sidebarAndSequentialButtonsStayInSyncAndResetScrolledRules() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var guide = new HowToPlayScreen(() -> {}, () -> {});
            guide.setSize(1000, 690);
            layout(guide);
            assertFalse(button(guide, "Previous").isEnabled());
            assertFalse(children(guide).anyMatch(c -> c instanceof JButton b && "All topics".equals(b.getText())));
            for (GuideTopic topic : GuideTopic.values()) {
                assertTrue(button(guide, topic.title).isSelected());
                assertEquals(1, children(guide).filter(JButton.class::isInstance)
                        .map(JButton.class::cast).filter(JButton::isSelected).count());
                if (topic != GuideTopic.WIN) button(guide, "Next").doClick(0);
            }
            assertFalse(button(guide, "Next").isEnabled());
            button(guide, "Previous").doClick(0);
            assertTrue(button(guide, "Playing with AI").isSelected());
            button(guide, "Special rules  +").doClick(0);
            layout(guide);
            layout(guide);
            var scroll = children(guide).filter(JScrollPane.class::isInstance)
                    .map(JScrollPane.class::cast).findFirst().orElseThrow();
            JButton objective = button(guide, "Game Objective");
            Point before = SwingUtilities.convertPoint(objective, 0, 0, guide);
            scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
            assertTrue(scroll.getViewport().getViewPosition().y > 0);
            assertEquals(before, SwingUtilities.convertPoint(objective, 0, 0, guide));
            button(guide, "Difficulty Levels").doClick(0);
            layout(guide);
            assertEquals(0, scroll.getViewport().getViewPosition().y);
            assertFalse(button(guide, "Special rules  +").isSelected());
            button(guide, "Back to Home").doClick(0);
            assertTrue(objective.isSelected());
        });
    }

    @Test
    void difficultyShowsDiceEquationAndEightOrderedSquares() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var guide = new HowToPlayScreen(() -> {});
            button(guide, "Difficulty Levels").doClick(0);
            var labels = children(guide).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                    .map(JLabel::getText).filter(java.util.Objects::nonNull).toList();
            for (String text : new String[]{"Easy", "Medium", "Hard", "Castle Exit", "Home Track", "Multiplier of 1"})
                assertTrue(labels.contains(text));
            assertTrue(labels.stream().anyMatch(text -> text.contains("4 × (3 − 1) = 8")));
            assertEquals(2, children(guide).filter(DiceFacePanel.class::isInstance).count());
            assertEquals(java.util.List.of("1", "2", "3", "4", "5", "6", "7", "8"),
                    labels.stream().filter(t -> t.matches("[1-8]")).toList());
        });
    }

    @Test
    void diceRenderInALiveSwingWindow() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            try {
                var guide = new HowToPlayScreen(() -> {}, () -> {});
                window.setContentPane(guide);
                window.setSize(1020, 740);
                window.setVisible(true);
                guide.paintImmediately(guide.getVisibleRect());
                button(guide, "Dice Rules").doClick(0);
                window.validate();
                guide.paintImmediately(guide.getVisibleRect());
            } finally {
                window.dispose();
            }
        });
    }

    @Test
    void practiceAndHomeStayAvailableInsideLessons() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicInteger home = new AtomicInteger();
            AtomicInteger practice = new AtomicInteger();
            var guide = new HowToPlayScreen(home::incrementAndGet, practice::incrementAndGet);
            button(guide, "Start Tutorial").doClick(0);
            button(guide, "Playing with AI").doClick(0);
            button(guide, "Start Tutorial").doClick(0);
            assertTrue(button(guide, "Game Objective").isSelected());
            button(guide, "Back to Home").doClick(0);
            assertEquals(2, practice.get());
            assertEquals(1, home.get());
            assertTrue(button(guide, "Starting a Game").isEnabled());
        });
    }

    @Test
    void guideCoversComputerTurnsAndChainedEffects() {
        for (String term : new String[]{"Play with Friends", "Play with AI", "avatar", "automatically"})
            assertTrue(GuideTopic.SETUP.html.contains(term));
        for (String term : new String[]{"1–3", "offline", "incorrectly", "same rules", "legal move"})
            assertTrue(GuideTopic.AI.html.contains(term));
        for (String term : new String[]{"rounded up", "UltraBoost", "three steps", "owner resolves",
                "Skip your next turn", "final home", "castle", "Double Blocks"})
            assertTrue(GuideTopic.SURPRISE.html.contains(term));
    }

    private static JButton button(Container parent, String text) {
        return children(parent).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(b -> text.equals(b.getText())).findFirst().orElseThrow();
    }

    private static Stream<Component> children(Container parent) {
        return Arrays.stream(parent.getComponents()).flatMap(c -> c instanceof Container child
                ? Stream.concat(Stream.of(child), children(child)) : Stream.of(c));
    }

    private static void layout(Container parent) {
        parent.doLayout();
        for (Component c : parent.getComponents()) if (c instanceof Container child) layout(child);
    }
}
