package us.hebi.mobilefx.sampler;

import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.MobileRoot;

import java.util.function.Consumer;

/**
 * The bar under the chat: an add button, the field that grows with its text up to six lines, and a send button that
 * shows a waveform while the field is empty. iOS keeps the send button in the field as Messages does, Android has
 * add, emoji and camera in the field and the send button beside it (chat.css). After MatrixFX's Composer.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class ChatComposer extends HBox {

    ChatComposer() {
        getStyleClass().add("chat-composer");
        // the list gives way instead: a VBox short of room shrinks every child, and the S20's keyboard leaves less
        // than the list asks for, which held the field at one line
        setMinHeight(USE_PREF_SIZE);

        field.setPromptText("Message");
        field.setWrapText(true);
        field.setPrefRowCount(1);
        InputTraits.setMaxRows(field, MAX_LINES);
        InputTraits.setCapitalization(field, InputTraits.Capitalization.SENTENCES);
        field.textProperty().addListener((obs, old, text) -> update());
        HBox.setHgrow(field, Priority.ALWAYS);
        add.setIcon(Icons.ADD);
        add.getStyleClass().add("add");
        attach.setIcon(Icons.ADD);
        attach.getStyleClass().add("add");
        emoji.getStyleClass().add("emoji");
        camera.setIcon(Icons.CAMERA);
        camera.getStyleClass().add("camera");
        inside.getStyleClass().add("inside");
        send.getStyleClass().add("send");
        var box = new HBox(attach, field, emoji, camera, inside);
        box.getStyleClass().add("chat-field");
        HBox.setHgrow(box, Priority.ALWAYS);
        // the stylesheet decides which of the buttons a platform shows
        for (var button : new IconButton[]{add, attach, emoji, camera, inside, send}) {
            button.managedProperty().bind(button.visibleProperty());
        }
        getChildren().addAll(add, box, send);
        update();

        sceneProperty().addListener((obs, old, scene) -> {
            if (keyboardRoot != null) {
                keyboardRoot.keyboardOverlapProperty().removeListener(keyboardChanged);
            }
            keyboardRoot = scene == null ? null : MobileRoot.of(this);
            if (keyboardRoot != null) {
                keyboardRoot.keyboardOverlapProperty().addListener(keyboardChanged);
            }
        });
    }

    TextArea getField() {
        return field;
    }

    void setOnSend(Consumer<String> onSend) {
        this.onSend = onSend;
    }

    /**
     * What the add and camera buttons do, e.g. send a photo
     */
    void setOnPhoto(Runnable onPhoto) {
        add.setOnAction(event -> onPhoto.run());
        attach.setOnAction(event -> onPhoto.run());
        camera.setOnAction(event -> onPhoto.run());
    }

    // the text sent and the field empty again, nothing for a blank one, whose button shows the waveform
    private void send() {
        String text = field.getText();
        if (text != null && !text.isBlank()) {
            field.clear();
            if (onSend != null) {
                onSend.accept(text.strip());
            }
        }
    }

    private void update() {
        boolean empty = field.getText() == null || field.getText().isBlank();
        inside.setIcon(empty ? WAVEFORM : ARROW_UP);
        send.setIcon(empty ? GRAPHIC_EQ : Icons.SEND);
        pseudoClassStateChanged(EMPTY, empty);
    }

    // The field keeps the focus only while the keyboard is up, as in the messengers: a back that hides it leaves no
    // blinking caret behind, which costs a frame per blink
    private void keyboardChanged(double old, double height) {
        if (old > 0 && height <= 0) {
            InputTraits.clearFocus(field);
        }
    }

    private static final int MAX_LINES = 6;
    private static final PseudoClass EMPTY = PseudoClass.getPseudoClass("empty");
    // the arrow of iOS Messages' send button, on the button's filled capsule, which Icons.ARROW_CIRCLE_UP draws as a ring
    private static final Icon ARROW_UP = Icon.ofPath("arrow_up", "Send", "M12 18V6.5M6.5 11.5L12 6l5.5 5.5");
    // the audio message's glyph of iOS Messages: five bars 2 pt wide at a 4 pt pitch, 4 / 8 / 16 / 8 / 4 pt high
    private static final Icon WAVEFORM = Icon.ofPath("waveform", "Record audio", "M4 11v2M8 9v6M12 5v14M16 9v6M20 11v2");
    // Google Messages': seven bars 2 dp wide at a 3 dp pitch, 4 / 14 / 10 / 20 / 10 / 14 / 4 dp high
    private static final Icon GRAPHIC_EQ = Icon.ofPath("graphic_eq", "Record audio", "M3 11v2M6 6v12M9 8v8M12 3v18M15 8v8M18 6v12M21 11v2");

    private final TextArea field = new TextArea();
    private final IconButton add = new IconButton();
    private final IconButton attach = new IconButton();
    private final IconButton emoji = new IconButton(Icons.EMOJI, () -> field.insertText(field.getCaretPosition(), THUMBS_UP));
    private final IconButton camera = new IconButton();
    private final IconButton inside = new IconButton(WAVEFORM, this::send);
    private final IconButton send = new IconButton(Icons.SEND, this::send);
    private final ChangeListener<Number> keyboardChanged = (obs, old, height) -> keyboardChanged(old.doubleValue(), height.doubleValue());
    private MobileRoot keyboardRoot;
    private Consumer<String> onSend;

    private static final String THUMBS_UP = "👍";

}
