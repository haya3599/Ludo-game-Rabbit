package Controller;

import View.EffectSettings;
import View.TutorialMilestone;
import View.TutorialScreen;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.Container;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TutorialLaunchTest {
    @Test
    void offersBothChoicesAfterEitherPreviousChoice() throws Exception {
        var screens = new ArrayList<JComponent>();
        var destinations = new ArrayList<ScreenId>();
        var tutorial = new TutorialController(EffectSettings.inMemory(), null, screens::add, destinations::add);
        for (String choice : new String[]{"Start Tutorial", "Skip & Play", "Start Tutorial"}) {
            var ready = new CountDownLatch(1);
            try {
                SwingUtilities.invokeAndWait(() -> {
                    screens.clear();
                    destinations.clear();
                    tutorial.welcome();
                    var welcome = assertInstanceOf(TutorialMilestone.class, screens.get(0));
                    var panel = welcome.getComponent(0);
                    panel.addComponentListener(new ComponentAdapter() {
                        @Override public void componentShown(ComponentEvent event) {
                            ready.countDown();
                        }
                    });
                    if (panel.isVisible()) ready.countDown();
                });
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                SwingUtilities.invokeAndWait(() -> {
                    var start = button(screens.get(0), "Start Tutorial");
                    var skip = button(screens.get(0), "Skip & Play");
                    assertNotNull(start);
                    assertNotNull(skip);
                    if (choice.equals("Start Tutorial")) {
                        start.doClick(0);
                        assertInstanceOf(TutorialScreen.class, screens.get(1));
                        assertTrue(destinations.isEmpty());
                        var skipTutorial = button(screens.get(1), "Skip Tutorial");
                        assertNotNull(skipTutorial);
                        skipTutorial.doClick(0);
                    } else {
                        skip.doClick(0);
                        assertEquals(1, screens.size());
                    }
                    assertEquals(java.util.List.of(ScreenId.HOME), destinations);
                });
            } finally {
                SwingUtilities.invokeAndWait(tutorial::close);
            }
        }
    }

    private static JButton button(Container parent, String text) {
        for (var child : parent.getComponents()) {
            if (child instanceof JButton b && text.equals(b.getText())) return b;
            if (child instanceof Container nested) {
                JButton found = button(nested, text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
