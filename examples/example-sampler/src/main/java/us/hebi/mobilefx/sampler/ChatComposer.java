package us.hebi.mobilefx.sampler;

import javafx.css.PseudoClass;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.InputTraits;

import java.util.function.Consumer;

/**
 * The bar below the chat with an add button, a text field that grows up to six lines, and a send button. The send
 * button shows a waveform while the field is empty. The stylesheet arranges the buttons for each platform (chat.css):
 * <ul>
 * <li>iOS: the send button is inside the field like in Messages, and the add button is beside it
 * <li>Android: the add, emoji, and camera buttons are inside the field, and the send button is beside it
 * </ul>
 * Modeled after Composer in MatrixFX.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class ChatComposer extends HBox {

    ChatComposer() {
        getStyleClass().add("chat-composer");
        // A small VBox shrinks every child, so a keyboard could shrink everything to one line. The min height keeps the
        // composer at full size, so it only shrinks the list.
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
    }

    TextArea getField() {
        return field;
    }

    void setOnSend(Consumer<String> onSend) {
        this.onSend = onSend;
    }

    /**
     * Sets the action of the add and camera buttons, e.g., to send a photo
     */
    void setOnPhoto(Runnable onPhoto) {
        add.setOnAction(event -> onPhoto.run());
        attach.setOnAction(event -> onPhoto.run());
        camera.setOnAction(event -> onPhoto.run());
    }

    // Sends the text and clears the field. A blank field sends nothing, because the button shows the waveform.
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

    private static final int MAX_LINES = 6;
    private static final PseudoClass EMPTY = PseudoClass.getPseudoClass("empty");
    // The arrow of the send button in iOS Messages. The button already draws the filled capsule, while
    // Icons.ARROW_CIRCLE_UP would add a ring.
    private static final Icon ARROW_UP = Icon.ofPath("arrow_up", "Send", "M12 18V6.5M6.5 11.5L12 6l5.5 5.5");
    // the audio message glyph of iOS Messages: five bars 2 pt wide at a 4 pt pitch, 4 / 8 / 16 / 8 / 4 pt high
    private static final Icon WAVEFORM = Icon.ofPath("waveform", "Record audio", "M4 11v2M8 9v6M12 5v14M16 9v6M20 11v2");
    // the glyph of Google Messages: seven bars 2 dp wide at a 3 dp pitch, 4 / 14 / 10 / 20 / 10 / 14 / 4 dp high
    private static final Icon GRAPHIC_EQ = Icon.ofPath("graphic_eq", "Record audio", "M3 11v2M6 6v12M9 8v8M12 3v18M15 8v8M18 6v12M21 11v2");

    private final TextArea field = new TextArea();
    private final IconButton add = new IconButton();
    private final IconButton attach = new IconButton();
    private final IconButton emoji = new IconButton(Icons.EMOJI, () -> field.insertText(field.getCaretPosition(), THUMBS_UP));
    private final IconButton camera = new IconButton();
    private final IconButton inside = new IconButton(WAVEFORM, this::send);
    private final IconButton send = new IconButton(Icons.SEND, this::send);
    private Consumer<String> onSend;

    private static final String THUMBS_UP = "👍";

}
