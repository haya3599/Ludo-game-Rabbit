package View;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class AdminLoginTest {
    private JPanel screen;
    private JTextField email;
    private JPasswordField password;
    private JButton submit;
    private final AtomicReference<char[]> submitted = new AtomicReference<>();
    private final CountDownLatch finished = new CountDownLatch(1);

    @BeforeEach
    void openLogin() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            screen = AdminForms.login(false, (name, address, secret) -> {
                submitted.set(secret);
                throw new SecurityException("Private account details");
            }, ignored -> fail("Unexpected login"), () -> {});
            email = find(JTextField.class).filter(field -> !(field instanceof JPasswordField)).findFirst().orElseThrow();
            password = find(JPasswordField.class).findFirst().orElseThrow();
            submit = button("Sign In");
            submit.addPropertyChangeListener("enabled", event -> {
                if (submit.isEnabled()) {
                    finished.countDown();
                }
            });
            screen.setSize(1004, 701);
            layout();
        });
    }

    @Test
    void requiredFieldsAreAccessibleAndClearIndependentlyWithoutMovingControls() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("Email", email.getAccessibleContext().getAccessibleName());
            assertEquals("Password", password.getAccessibleContext().getAccessibleName());
            Rectangle before = bounds(submit);
            submit.doClick(0);
            layout();
            assertEquals(before, bounds(submit));
            assertEquals("Enter your email address.", description(email));
            assertEquals("Enter your password.", description(password));
            assertEquals(List.of(description(email), description(password)), messages());
            assertEquals(2, alertCount());
            var errors = find(JTextArea.class).map(this::bounds).toList();
            assertTrue(errors.get(0).y >= bounds(email).getMaxY());
            assertTrue(errors.get(0).getMaxY() <= bounds(password).y);
            assertTrue(errors.get(1).y >= bounds(password).getMaxY());
            assertTrue(errors.get(1).getMaxY() <= before.y);

            email.setText("missing-domain@");
            assertNull(description(email));
            assertEquals(1, alertCount());
            assertEquals(List.of("Enter your password."), messages());
            password.setText("   ");
            assertNull(description(password));
            assertEquals(0, alertCount());
            email.postActionEvent();
            assertEquals(List.of("Enter a valid email address.", "Enter your password."), messages());
            password.setText("keep this password");
            submit.doClick(0);
            assertEquals(List.of("Enter a valid email address."), messages());
            assertArrayEquals("keep this password".toCharArray(), password.getPassword());
            assertTrue(submit.isEnabled());
            assertNull(submitted.get());
        });
    }

    @ParameterizedTest
    @CsvSource({
            "'', example, Enter your email address.,",
            "'   ', example, Enter your email address.,",
            "not-an-email, example, Enter a valid email address.,",
            "admin@example, example, Enter a valid email address.,",
            "admin@-example.test, example, Enter a valid email address.,",
            "admin@a..test, example, Enter a valid email address.,",
            "admin@example.test, '', , Enter your password.",
            "' Admin+Team@Example.Test ', '   ', , Enter your password."
    })
    void onlyTheInvalidFieldGetsFeedback(String address, String secret, String emailError, String passwordError)
            throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            email.setText(address);
            password.setText(secret);
            Rectangle emailBefore = bounds(email);
            Rectangle passwordBefore = bounds(password);
            submit.doClick(0);
            layout();
            assertTrue(submit.isEnabled());
            assertNull(submitted.get());
            assertEquals(emailError, description(email));
            assertEquals(passwordError, description(password));
            assertEquals(List.of(emailError == null ? passwordError : emailError), messages());
            assertEquals(1, alertCount());
            assertEquals(emailBefore, bounds(email));
            assertEquals(passwordBefore, bounds(password));
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void enterFromEitherFieldShowsOnePrivateErrorUntilEitherFieldChanges(boolean useEmail) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            email.setText(" Admin@Example.Test ");
            password.setText("wrong");
            char mask = password.getEchoChar();
            button("Show password").doClick(0);
            assertFalse(password.echoCharIsSet());
            button("Hide password").doClick(0);
            assertEquals(mask, password.getEchoChar());
            button("Show password").doClick(0);
            (useEmail ? email : password).postActionEvent();
            assertFalse(submit.isEnabled());
            assertFalse(button("Show password").isEnabled());
            assertEquals(mask, password.getEchoChar());
            assertEquals(0, password.getPassword().length);
        });
        assertTrue(finished.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertArrayEquals(new char[5], submitted.get());
            String error = "The email or password is incorrect.";
            assertEquals(List.of(error), messages());
            assertEquals(1, alertCount());
            assertEquals(error, description(email));
            assertEquals(error, description(password));
            assertTrue(email.isEditable() && password.isEditable());
            (useEmail ? email : password).setText("edited");
            assertTrue(messages().isEmpty());
            assertEquals(0, alertCount());
            assertNull(description(email));
            assertNull(description(password));
        });
    }

    private static String description(JTextField field) {
        return field.getAccessibleContext().getAccessibleDescription();
    }

    private List<String> messages() {
        return find(JTextArea.class).map(JTextArea::getText).filter(text -> !text.isBlank()).toList();
    }

    private long alertCount() {
        return find(JLabel.class).filter(label -> label.getIcon() != null)
                .filter(label -> "Error".equals(label.getAccessibleContext().getAccessibleName())).count();
    }

    private JButton button(String text) {
        return find(JButton.class).filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    private Rectangle bounds(Component component) {
        return SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), screen);
    }

    private void layout() {
        find(Container.class).forEach(Container::doLayout);
    }

    private <T> Stream<T> find(Class<T> type) {
        return components(screen).filter(type::isInstance).map(type::cast);
    }

    private static Stream<Component> components(Component component) {
        if (component instanceof Container container) {
            return Stream.concat(Stream.of(component), Arrays.stream(container.getComponents())
                    .flatMap(AdminLoginTest::components));
        }
        return Stream.of(component);
    }
}
