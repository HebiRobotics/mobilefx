package us.hebi.mobilefx.host;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.InputTraits.ContentType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The autofill form for Android. It contains the fields with a content type on the page, sheet, or dialog of the
 * focused field, in the order of the scene and each with an id, the bounds, and the text. A value from the service goes
 * into the field with that id. The form is committed after the return key of the last field and when the form leaves
 * the scene.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class AutofillFormTest {

    @BeforeAll
    public static void startToolkit() throws Exception {
        ControlTextTest.startToolkit();
    }

    @Test
    public void collectsTheFieldsWithAContentTypeOfThePaneInOrder() {
        var name = ControlTextTest.fx(TextField::new);
        var plain = ControlTextTest.fx(TextField::new);
        var email = ControlTextTest.fx(TextField::new);
        var hidden = ControlTextTest.fx(TextField::new);
        var disabled = ControlTextTest.fx(TextField::new);
        var password = ControlTextTest.fx(PasswordField::new);
        var onSheet = ControlTextTest.fx(PasswordField::new);
        InputTraits.setContentType(name, ContentType.NAME);
        InputTraits.setContentType(email, ContentType.USERNAME);
        InputTraits.setContentType(hidden, ContentType.USERNAME);
        InputTraits.setContentType(disabled, ContentType.USERNAME);
        ControlTextTest.run(() -> {
            hidden.setVisible(false);
            disabled.setDisable(true);
            var page = pane(new VBox(name, plain, email, hidden, disabled, password));
            var sheet = pane(new VBox(onSheet));
            new VBox(page, sheet);
        });
        assertEquals(List.of(name, email, password), ControlTextTest.fx(() -> AutofillForm.collectFields(email)),
                "the page's, a password field's implied one too");
        assertEquals(List.of(name, email, password), ControlTextTest.fx(() -> AutofillForm.collectFields(password)));
        assertEquals(List.of(), ControlTextTest.fx(() -> AutofillForm.collectFields(plain)), "a field without one has none");
        assertEquals(List.of(onSheet), ControlTextTest.fx(() -> AutofillForm.collectFields(onSheet)), "the sheet's");
    }

    // Without a page, sheet, or dialog, the form has the fields of the whole scene
    @Test
    public void encodesIdsBoundsAndTexts() {
        var email = ControlTextTest.fx(() -> new TextField("ada\\lovelace"));
        var address = ControlTextTest.fx(() -> new TextArea("Main Street 1\nFlat 2"));
        InputTraits.setContentType(email, ContentType.USERNAME);
        InputTraits.setContentType(address, ContentType.STREET_ADDRESS);
        show(new VBox(20, email, address));
        try {
            var form = ControlTextTest.fx(() -> AutofillForm.collectFields(address));
            assertEquals(List.of(email, address), form);
            var lines = ControlTextTest.fx(() -> AutofillForm.encode(form, address)).split("\n");
            assertEquals(2, lines.length);
            assertEquals(List.of(String.valueOf(AccessibleTree.getId(email)), "1", "0"), List.of(lines[0].split("\t")).subList(0, 3));
            assertEquals(List.of(String.valueOf(AccessibleTree.getId(address)), "11", "1"), List.of(lines[1].split("\t")).subList(0, 3));
            assertNotEquals(AccessibleTree.getId(email), AccessibleTree.getId(address));
            assertEquals(screenBounds(address), List.of(lines[1].split("\t")).subList(3, 7));
            assertEquals("ada\\\\lovelace", lines[0].split("\t")[7], "a backslash escaped");
            assertEquals("Main Street 1\\nFlat 2", lines[1].split("\t")[7], "a line break escaped");
        } finally {
            ControlTextTest.run(() -> TextInputTest.hide(email));
        }
    }

    @Test
    public void fillsTheFieldOfTheId() {
        var email = ControlTextTest.fx(TextField::new);
        var password = ControlTextTest.fx(PasswordField::new);
        InputTraits.setContentType(email, ContentType.USERNAME);
        var stage = show(new VBox(email, password));
        try {
            ControlTextTest.run(() -> {
                email.requestFocus();
                AutofillForm.sendForm(email);
            });
            ControlTextTest.run(() -> AutofillForm.fill(AccessibleTree.getId(password), "secret"));
            assertEquals("", ControlTextTest.fx(email::getText));
            assertEquals("secret", ControlTextTest.fx(password::getText));
            assertEquals(6, ControlTextTest.fx(password::getCaretPosition), "the caret at the end");
            ControlTextTest.run(() -> AutofillForm.fill(AccessibleTree.getId(email), "ada"));
            assertEquals("ada", ControlTextTest.fx(email::getText));
            ControlTextTest.run(() -> AutofillForm.fill(Integer.MAX_VALUE, "nobody"));
            assertEquals("ada", ControlTextTest.fx(email::getText), "an id of no field");
            assertEquals("secret", ControlTextTest.fx(password::getText));
        } finally {
            // The stock skin restarts the blinking caret whenever it moves, even without the focus. Losing the focus
            // moves the caret to 0, so it goes there first
            ControlTextTest.run(() -> {
                for (TextField field : List.of(email, password)) {
                    field.requestFocus();
                    field.positionCaret(0);
                }
                stage.getScene().getRoot().requestFocus();
                stage.hide();
            });
        }
    }

    // TextInput passes on each focused field. The commit comes after the return key of the last field, and when the
    // page goes away
    @Test
    public void commitsAfterTheLastFieldAndWhenTheFormGoes() {
        var forms = new ArrayList<String>();
        var commits = new int[1];
        var email = ControlTextTest.fx(TextField::new);
        var password = ControlTextTest.fx(PasswordField::new);
        var search = ControlTextTest.fx(TextField::new);
        InputTraits.setContentType(email, ContentType.USERNAME);
        var page = ControlTextTest.fx(() -> pane(new VBox(email, password)));
        var root = ControlTextTest.fx(() -> new StackPane(page));
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(root, search), 300, 400);
            TextInput.addListeners(scene);
            AutofillForm.jvmForms = forms::add;
            AutofillForm.jvmCommits = () -> commits[0]++;
            var shown = new Stage();
            shown.setScene(scene);
            shown.show();
            email.requestFocus();
        });
        try {
            waitForRunLater();
            assertEquals(1, forms.size());
            assertEquals("1", forms.getLast().split("\n")[0].split("\t")[2], "the email field focused");
            ControlTextTest.run(() -> TextInput.press(email, KeyCode.ENTER));
            assertEquals(0, commits[0], "not after the first field");
            ControlTextTest.run(password::requestFocus);
            waitForRunLater();
            assertEquals(2, forms.size());
            assertEquals("1", forms.getLast().split("\n")[1].split("\t")[2], "the password field focused");
            ControlTextTest.run(() -> TextInput.press(password, KeyCode.ENTER));
            assertEquals(1, commits[0], "after the last field");
            ControlTextTest.run(search::requestFocus);
            waitForRunLater();
            assertEquals("", forms.getLast(), "a field without a content type has no form");
            assertEquals(1, commits[0]);
            ControlTextTest.run(() -> root.getChildren().clear());
            assertEquals(2, commits[0], "the page went");
        } finally {
            ControlTextTest.run(() -> {
                AutofillForm.jvmForms = null;
                AutofillForm.jvmCommits = null;
                TextInputTest.hide(search);
            });
        }
    }

    // with the role description of a page, sheet or dialog
    private static <T extends Node> T pane(T node) {
        node.setAccessibleRoleDescription("pane");
        return node;
    }

    private static Stage show(VBox content) {
        return ControlTextTest.fx(() -> {
            var stage = new Stage();
            stage.setScene(new Scene(content, 300, 400));
            stage.show();
            return stage;
        });
    }

    private static List<String> screenBounds(Node node) {
        Bounds bounds = ControlTextTest.fx(() -> node.localToScreen(node.getBoundsInLocal()));
        return List.of(String.format(Locale.ROOT, "%.1f", bounds.getMinX()), String.format(Locale.ROOT, "%.1f", bounds.getMinY()),
                String.format(Locale.ROOT, "%.1f", bounds.getWidth()), String.format(Locale.ROOT, "%.1f", bounds.getHeight()));
    }

    // waits for the runLater of the focus listener
    private static void waitForRunLater() {
        for (int i = 0; i < 3; i++) {
            ControlTextTest.run(() -> {
            });
        }
    }

}
