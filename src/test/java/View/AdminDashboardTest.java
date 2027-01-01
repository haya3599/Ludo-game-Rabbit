package View;

import Model.AdminService.Account;
import Model.Difficulty;
import Model.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class AdminDashboardTest {
    private static final Map<Difficulty, Integer> COUNTS =
            Map.of(Difficulty.EASY, 7, Difficulty.MEDIUM, 0, Difficulty.HARD, 21);
    private static final Runnable IDLE = () -> {};

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "SUPER_ADMIN"})
    void dashboardUsesAccountAndCountsAndOnlyOffersAuthorizedActions(Role role) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var account = new Account(3, "Morgan Lee", "morgan@example.test", role, true, false);
            List<String> actions = new ArrayList<>();
            // Even a mistakenly supplied administrator callback must not expose that card to an Admin.
            JPanel page = AdminViews.dashboard(account, COUNTS, 4L, true,
                    () -> actions.add("questions"), () -> actions.add("accounts"),
                    () -> actions.add("password"), () -> actions.add("logout"));
            assertTrue(find(page, JTextArea.class).anyMatch(t -> t.getText().contains(account.name())));
            assertNotNull(label(page, role.toString()));
            assertNotNull(label(page, "Password changed successfully."));
            assertEquals("28", value(page, "Total Questions"));
            assertEquals("7", value(page, "Easy Questions"));
            assertEquals("0", value(page, "Medium Questions"));
            assertEquals("21", value(page, "Hard Questions"));
            button(page, "Open Question Bank").doClick(0);
            button(page, "Change Password").doClick(0);
            button(page, "Log Out").doClick(0);
            assertEquals(List.of("questions", "password", "logout"), actions);
            if (role == Role.SUPER_ADMIN) {
                assertEquals("4", value(page, "Active Administrators"));
                button(page, "Manage Administrators").doClick(0);
                assertEquals("accounts", actions.get(3));
            } else {
                assertEquals(4, find(page, JLabel.class).filter(l -> l.getLabelFor() != null).count());
                assertTrue(find(page, JLabel.class).noneMatch(l -> "Admin Management".equals(l.getText())));
                assertEquals(3, find(page, JButton.class).count());
            }
        });
    }

    @Test
    void compactAndLargeLayoutsKeepNamesStatisticsAndControlsVisible() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var account = new Account(5, "W".repeat(100), "name@example.test", Role.SUPER_ADMIN, true, false);
            var page = AdminViews.dashboard(account, COUNTS, 20L, true, IDLE, IDLE, IDLE, IDLE);
            for (Dimension size : List.of(new Dimension(754, 502), new Dimension(1006, 703),
                    new Dimension(1166, 783), new Dimension(1600, 940), new Dimension(754, 540))) {
                layout(page, size);
                List<Rectangle> buttons = new ArrayList<>();
                find(page, JButton.class).forEach(button -> {
                    Rectangle bounds = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), page);
                    assertTrue(new Rectangle(size).contains(bounds), button.getText());
                    assertTrue(bounds.width >= button.getMinimumSize().width, button.getText());
                    assertTrue(buttons.stream().noneMatch(bounds::intersects));
                    assertTrue(button.isFocusable());
                    buttons.add(bounds);
                });
                assertEquals(4, buttons.size());
                find(page, JLabel.class).filter(label -> label.getLabelFor() != null).forEach(label ->
                        assertTrue(label.getWidth() >= label.getFontMetrics(label.getFont()).stringWidth(label.getText()),
                                label.getText() + " at " + size));
                find(page, JTextArea.class).forEach(text -> {
                    var end = assertDoesNotThrow(() -> text.modelToView2D(text.getDocument().getLength()));
                    assertTrue(end.getMaxY() <= text.getHeight(), text.getText() + " at " + size);
                });
            }
        });
    }

    @Test
    void passwordFeedbackIsInlineAndInvalidEntriesNeverReachTheService() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel page = AdminForms.changePassword(false, (current, secret) -> fail("Unexpected submission"),
                    ignored -> fail(), IDLE);
            layout(page, new Dimension(754, 502));
            var fields = find(page, JPasswordField.class).toList();
            JButton save = button(page, "Change Password");
            Rectangle original = save.getBounds();
            save.doClick(0);
            assertEquals(List.of("Enter your current password.", "Enter a new password.", "Confirm your new password."),
                    fields.stream().map(AdminDashboardTest::error).toList());
            fields.get(0).setText("previous password");
            fields.get(1).setText("short");
            fields.get(2).setText("other");
            save.doClick(0);
            assertNull(error(fields.get(0)));
            assertEquals("Use a password of 12 to 128 characters.", error(fields.get(1)));
            assertEquals("The passwords do not match.", error(fields.get(2)));
            fields.get(1).setText("a longer passphrase");
            assertNull(error(fields.get(1)));
            assertNull(error(fields.get(2)));
            layout(page, page.getSize());
            assertEquals(original, save.getBounds());
            button(page, "Back to Dashboard").doClick(0);
            assertTrue(fields.stream().allMatch(f -> f.getPassword().length == 0));
        });
    }

    @Test
    void mandatoryChangeShowsServiceRejectionOnTheTemporaryPasswordAndOnlyAllowsLogout() throws Exception {
        var finished = new CountDownLatch(1);
        var fields = new ArrayList<JPasswordField>();
        SwingUtilities.invokeAndWait(() -> {
            JPanel page = AdminForms.changePassword(true, (current, secret) -> {
                throw new SecurityException("The current password is incorrect.");
            }, ignored -> fail(), IDLE);
            fields.addAll(find(page, JPasswordField.class).toList());
            assertEquals(2, find(page, JButton.class).count());
            assertNotNull(button(page, "Log Out"));
            fields.get(0).setText("incorrect");
            fields.get(1).setText("new passphrase");
            fields.get(2).setText("new passphrase");
            button(page, "Change Password").addPropertyChangeListener("enabled", event -> {
                if (Boolean.TRUE.equals(event.getNewValue())) finished.countDown();
            });
            fields.get(2).postActionEvent();
            assertFalse(button(page, "Log Out").isEnabled());
        });
        assertTrue(finished.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("The temporary password is incorrect.", error(fields.get(0)));
            assertTrue(fields.stream().allMatch(f -> f.isEditable() && f.getPassword().length == 0));
            fields.get(0).setText("retry");
            assertNull(error(fields.get(0)));
        });
    }

    private static String error(JPasswordField field) {
        return field.getAccessibleContext().getAccessibleDescription();
    }

    private static String value(JPanel page, String text) {
        return ((JLabel) label(page, text).getLabelFor()).getText();
    }

    private static JLabel label(JPanel page, String text) {
        return find(page, JLabel.class).filter(item -> text.equals(item.getText())).findFirst().orElseThrow();
    }

    private static JButton button(JPanel page, String text) {
        return find(page, JButton.class).filter(item -> text.equals(item.getText())).findFirst().orElseThrow();
    }

    private static void layout(JPanel page, Dimension size) {
        page.setSize(size);
        find(page, Container.class).forEach(Container::doLayout);
    }

    private static <T> Stream<T> find(Component root, Class<T> type) {
        Stream<T> result = Stream.of(root).filter(type::isInstance).map(type::cast);
        return root instanceof Container group
                ? Stream.concat(result, Arrays.stream(group.getComponents()).flatMap(child -> find(child, type)))
                : result;
    }
}
