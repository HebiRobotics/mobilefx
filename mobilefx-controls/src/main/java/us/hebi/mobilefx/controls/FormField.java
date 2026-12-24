package us.hebi.mobilefx.controls;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.List;

/**
 * Text field with a label, and with a message below it if there is a problem with the input, such as a malformed
 * address. The other parts are optional:
 * <ul>
 * <li>an icon before the text, and a node such as an IconButton after it</li>
 * <li>a prefix and a suffix right next to the input</li>
 * <li>a supporting text below the field, which is hidden while there is a problem</li>
 * <li>a character counter below the field</li>
 * <li>a prompt text in the empty field, which otherwise shows the label</li>
 * </ul>
 * {@link #secure()} creates a field for a password with a button that shows the text, and {@link #multiline()} creates
 * a field for several lines of text.
 * <p>
 * Similar to TextField in Compose with a label, icons, and a supporting text. The prompt text is the placeholder in
 * Compose and in UITextField.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class FormField extends VBox {

    public FormField() {
        this(new TextField());
    }

    private FormField(TextInputControl field) {
        this.field = field;
        getStyleClass().add("form-field");
        label.getStyleClass().addAll("name", TextRole.FOOTNOTE.getStyleClass());
        label.textProperty().addListener((obs, old, text) -> {
            updatePrompt();
            pseudoClassStateChanged(NAMED, text != null && !text.isEmpty());
        });
        field.skinProperty().addListener(obs -> updatePrompt());
        // a screen reader reads the label as the label of the field, and not a second time before the field
        label.setLabelFor(field);
        field.getStyleClass().add(TextRole.BODY.getStyleClass());
        // focus only on a tap, since a focused field at start would open the keyboard
        field.setFocusTraversable(false);
        problem.getStyleClass().addAll("problem", TextRole.FOOTNOTE.getStyleClass());
        problem.setWrapText(true);
        Nodes.bindShown(problem, problem.textProperty().isNotEmpty());
        problem.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(problem, Priority.ALWAYS);
        supportingText.getStyleClass().addAll("supporting", TextRole.FOOTNOTE.getStyleClass());
        supportingText.setWrapText(true);
        Nodes.bindShown(supportingText,
                supportingText.textProperty().isNotEmpty().and(problem.visibleProperty().not()));
        supportingText.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(supportingText, Priority.ALWAYS);
        counter.getStyleClass().addAll("counter", TextRole.FOOTNOTE.getStyleClass());
        counter.setMinWidth(Region.USE_PREF_SIZE);
        Nodes.bindShown(counter, counter.textProperty().isNotEmpty());
        field.textProperty().addListener(obs -> updateCounter());
        // Consumes the event like TextField does with Enter if it has an onAction. The form fires a separate event,
        // like ComboBox does for its editor.
        field.addEventHandler(ActionEvent.ACTION, event -> {
            if (getOnAction() != null) {
                event.consume();
                fireEvent(new ActionEvent(this, this));
            }
        });
        field.accessibleHelpProperty().addListener((obs, old, value) -> {
            if (!writingHelp) {
                help = value;
            }
        });
        footer.getStyleClass().add("footer");
        footer.getChildren().addAll(problem, supportingText, counter);
        Nodes.bindShown(footer,
                problem.visibleProperty().or(supportingText.visibleProperty()).or(counter.visibleProperty()));
        box.getStyleClass().add("box");
        // Pos is logical, so the slots mirror under RTL
        box.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(field, Priority.ALWAYS);
        leading.getStyleClass().add("leading");
        trailing.getStyleClass().add("trailing");
        prefix.getStyleClass().addAll("prefix", TextRole.BODY.getStyleClass());
        suffix.getStyleClass().addAll("suffix", TextRole.BODY.getStyleClass());
        // never cut off, the text gets less room instead. OutlinedTextField in Compose also measures them first.
        prefix.setMinWidth(Region.USE_PREF_SIZE);
        suffix.setMinWidth(Region.USE_PREF_SIZE);
        trailing.setMinWidth(Region.USE_PREF_SIZE);
        prefix.textProperty().addListener(obs -> updateSlots());
        suffix.textProperty().addListener(obs -> updateSlots());
        box.getChildren().addAll(leading, prefix, field, suffix, trailing);
        updateSlots();
        getChildren().addAll(label, box, footer);
    }

    public FormField(String label, String value) {
        this();
        setText(value);
        setLabel(label);
    }

    /**
     * Creates a field for a password. The text is masked until users tap on the eye button after it.
     */
    public static FormField secure() {
        var form = new FormField(new PasswordField());
        var reveal = new IconButton();
        reveal.setIcon(Icons.VISIBILITY);
        reveal.setOnAction(event -> {
            boolean revealed = !form.field.getPseudoClassStates().contains(CaretTextFieldSkin.REVEALED);
            form.field.pseudoClassStateChanged(CaretTextFieldSkin.REVEALED, revealed);
            reveal.setIcon(revealed ? Icons.VISIBILITY_OFF : Icons.VISIBILITY);
        });
        form.setTrailing(reveal);
        return form;
    }

    /**
     * Creates a field for several lines of text. It starts with one row and grows with the text, without a limit unless
     * {@link #setMaxRows} sets one. Similar to TextField without singleLine in Compose. On iOS it is like a UITextView
     * with the rounded border of a UITextField.
     */
    public static FormField multiline() {
        var form = new FormField(new TextArea());
        form.updateRows();
        return form;
    }

    /**
     * The text control inside: a TextField, a PasswordField for {@link #secure()}, or a TextArea for
     * {@link #multiline()}
     */
    public TextInputControl getEditor() {
        return field;
    }

    /**
     * The label of the field. On iOS it is above the field, and the empty field also shows it if there is no prompt
     * text. On Android it is the floating label, which is inside the empty field and moves onto the outline.
     */
    public final StringProperty labelProperty() {
        return label.textProperty();
    }

    public final String getLabel() {
        return label.getText();
    }

    public final void setLabel(String value) {
        label.setText(value);
    }

    /**
     * A hint in the empty field, such as an example of the input. If the hint is empty or null, the field shows the
     * label instead.
     */
    public final StringProperty promptTextProperty() {
        return promptText;
    }

    public final String getPromptText() {
        return promptText.get();
    }

    public final void setPromptText(String text) {
        promptText.set(text);
    }

    /**
     * The text of the field as it was typed
     */
    public final StringProperty textProperty() {
        return field.textProperty();
    }

    /**
     * Returns the text of the field as it was typed, or an empty string if there is none
     */
    public final String getText() {
        return field.getText() == null ? "" : field.getText();
    }

    public final void setText(String value) {
        field.setText(value);
    }

    /**
     * An icon before the text, null for none
     */
    public final ObjectProperty<Icon> leadingIconProperty() {
        return leadingIcon;
    }

    public final Icon getLeadingIcon() {
        return leadingIcon.get();
    }

    public final void setLeadingIcon(Icon icon) {
        leadingIcon.set(icon);
    }

    /**
     * A node after the text, such as an IconButton that clears it, null for none
     */
    public final ObjectProperty<Node> trailingProperty() {
        return trailingNode;
    }

    public final Node getTrailing() {
        return trailingNode.get();
    }

    public final void setTrailing(Node node) {
        trailingNode.set(node);
    }

    /**
     * A text right before the input, such as a currency. Empty or null for none.
     */
    public final StringProperty prefixProperty() {
        return prefix.textProperty();
    }

    public final String getPrefix() {
        return prefix.getText();
    }

    public final void setPrefix(String text) {
        prefix.setText(text);
    }

    /**
     * A text right after the input, such as a unit. Empty or null for none.
     */
    public final StringProperty suffixProperty() {
        return suffix.textProperty();
    }

    public final String getSuffix() {
        return suffix.getText();
    }

    public final void setSuffix(String text) {
        suffix.setText(text);
    }

    /**
     * A hint under the field, such as what the input is for, empty or null for none
     */
    public final StringProperty supportingTextProperty() {
        return supportingText.textProperty();
    }

    public final String getSupportingText() {
        return supportingText.getText();
    }

    public final void setSupportingText(String text) {
        supportingText.setText(text);
    }

    /**
     * The maximum number of characters. A counter below the field shows how many are used, such as "3/10". The default
     * is 0, which means no limit and no counter.
     */
    public final IntegerProperty maxLengthProperty() {
        return maxLength;
    }

    public final int getMaxLength() {
        return maxLength.get();
    }

    public final void setMaxLength(int max) {
        maxLength.set(max);
    }

    /**
     * The number of rows that a multiline field shows even with less text. The default is 1. If the maximum is lower,
     * the minimum wins. A field with a single line ignores this value.
     * <p>
     * This sets the pref row count of the text area, so it replaces a value that was set there. Similar to minLines in
     * Compose.
     */
    public final IntegerProperty minRowsProperty() {
        return minRows;
    }

    public final int getMinRows() {
        return minRows.get();
    }

    public final void setMinRows(int rows) {
        minRows.set(rows);
    }

    /**
     * The number of rows up to which a multiline field grows with the text before it scrolls. The default is
     * Integer.MAX_VALUE, which means no limit. A field with a single line ignores this value.
     * <p>
     * This replaces a value of InputTraits.setMaxRows on the text area. Similar to maxLines in Compose.
     */
    public final IntegerProperty maxRowsProperty() {
        return maxRows;
    }

    public final int getMaxRows() {
        return maxRows.get();
    }

    public final void setMaxRows(int rows) {
        maxRows.set(rows);
    }

    // As validateMinMaxLines in Compose, but without the check for min <= max because the minimum wins here
    private static int requireRows(int rows, String which) {
        if (rows < 1) {
            throw new IllegalArgumentException(which + " rows " + rows + " must be at least 1");
        }
        return rows;
    }

    /**
     * The message about what is wrong with the input, or empty or null if nothing is wrong. While there is a
     * problem, the message is also the accessible help of the field. Afterwards the help set by the app returns.
     */
    public final StringProperty problemProperty() {
        return problemMessage;
    }

    public final String getProblem() {
        return problemMessage.get();
    }

    public final void setProblem(String message) {
        problemMessage.set(message);
    }

    /**
     * Called when users press Return, for all kinds of fields. In a multiline field Return adds a new line, unless the
     * return key of {@link #getEditor()} is set to an action with InputTraits.setReturnKey. Similar to
     * TextField.onAction and to the keyboard actions in Compose.
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public final EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public final void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    // The floating label in Material is the prompt by default. With a separate prompt text, the skin has to set the
    // label.
    private void updatePrompt() {
        boolean hint = getPromptText() != null && !getPromptText().isEmpty();
        String labelText = hint ? (getLabel() == null ? "" : getLabel()) : null;
        if (field.getSkin() instanceof MaterialTextFieldSkin skin) {
            skin.setLabelText(labelText);
        } else if (field.getSkin() instanceof MaterialTextAreaSkin skin) {
            skin.setLabelText(labelText);
        }
        field.setPromptText(hint ? getPromptText() : getLabel());
    }

    private void updateCounter() {
        int length = field.getText() == null ? 0 : field.getText().length();
        int max = getMaxLength();
        counter.setText(max <= 0 ? "" : Messages.format("field.counter", length, max));
    }

    // if the max is lower than the pref row count, the skin of the text area uses the pref row count
    private void updateRows() {
        if (field instanceof TextArea area) {
            area.setPrefRowCount(getMinRows());
            InputTraits.setMaxRows(area, getMaxRows());
        }
    }

    // the box draws the outline while any slot is visible, and the pseudo-classes tell the stylesheet which ones are
    private void updateSlots() {
        setSlotShown(leading, LEADING, !leading.getChildren().isEmpty());
        setSlotShown(prefix, PREFIX, prefix.getText() != null && !prefix.getText().isEmpty());
        setSlotShown(suffix, SUFFIX, suffix.getText() != null && !suffix.getText().isEmpty());
        setSlotShown(trailing, TRAILING, !trailing.getChildren().isEmpty());
        box.pseudoClassStateChanged(SLOTS, leading.isVisible() || prefix.isVisible() || suffix.isVisible() || trailing.isVisible());
    }

    private void setSlotShown(Node slot, PseudoClass state, boolean shown) {
        Nodes.setShown(slot, shown);
        box.pseudoClassStateChanged(state, shown);
    }

    private final Label label = new Label();
    private final TextInputControl field;
    private final Label problem = new Label();
    private final HBox box = new HBox() {
        // As calculateVerticalPosition in Compose. Without singleLine a prefix and a suffix are on the first line of
        // the text, and the icons stay in the middle (androidx 0fdef378, material3/internal/TextFieldImpl.kt:1260-1291,
        // 1867-1909).
        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            if (field instanceof TextArea) {
                double baseline = field.getLayoutY() + field.getBaselineOffset();
                for (Label affix : List.of(prefix, suffix)) {
                    // a translate, because another change of the layout position would request another layout
                    affix.setTranslateY(snapPositionY(baseline - affix.getBaselineOffset()) - affix.getLayoutY());
                }
            }
        }
    };
    private final StackPane leading = new StackPane();
    private final Label prefix = new Label();
    private final Label suffix = new Label();
    private final StackPane trailing = new StackPane();
    private final Label supportingText = new Label();
    private final Label counter = new Label();
    private final HBox footer = new HBox();
    private final ObjectProperty<Icon> leadingIcon = new SimpleObjectProperty<>(this, "leadingIcon") {
        @Override
        protected void invalidated() {
            leading.getChildren().setAll(get() == null ? List.of() : List.of(get().create()));
            updateSlots();
        }
    };
    private final ObjectProperty<Node> trailingNode = new SimpleObjectProperty<>(this, "trailing") {
        @Override
        protected void invalidated() {
            trailing.getChildren().setAll(get() == null ? List.of() : List.of(get()));
            updateSlots();
        }
    };
    private final IntegerProperty maxLength = new SimpleIntegerProperty(this, "maxLength") {
        @Override
        protected void invalidated() {
            int max = get();
            field.setTextFormatter(max <= 0 ? null : new TextFormatter<String>(
                    change -> change.getControlNewText().length() <= max ? change : null));
            updateCounter();
        }
    };
    private final IntegerProperty minRows = new SimpleIntegerProperty(this, "minRows", 1) {
        @Override
        public void set(int rows) {
            super.set(requireRows(rows, "min"));
        }

        @Override
        protected void invalidated() {
            updateRows();
        }
    };
    private final IntegerProperty maxRows = new SimpleIntegerProperty(this, "maxRows", Integer.MAX_VALUE) {
        @Override
        public void set(int rows) {
            super.set(requireRows(rows, "max"));
        }

        @Override
        protected void invalidated() {
            updateRows();
        }
    };
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>(this, "onAction") {
        @Override
        protected void invalidated() {
            setEventHandler(ActionEvent.ACTION, get());
        }
    };
    private final StringProperty promptText = new SimpleStringProperty(this, "promptText") {
        @Override
        protected void invalidated() {
            updatePrompt();
        }
    };
    private final StringProperty problemMessage = new SimpleStringProperty(this, "problem") {
        @Override
        protected void invalidated() {
            problem.setText(get() == null ? "" : get());
            field.pseudoClassStateChanged(INVALID, !problem.getText().isEmpty());
            box.pseudoClassStateChanged(INVALID, !problem.getText().isEmpty());
            writingHelp = true;
            field.setAccessibleHelp(problem.getText().isEmpty() ? help : problem.getText());
            writingHelp = false;
        }
    };
    private String help; // the accessible help that the app set on the field, restored when the problem clears
    private boolean writingHelp;

    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");
    private static final PseudoClass NAMED = PseudoClass.getPseudoClass("named");
    private static final PseudoClass SLOTS = PseudoClass.getPseudoClass("slots");
    private static final PseudoClass LEADING = PseudoClass.getPseudoClass("leading");
    private static final PseudoClass PREFIX = PseudoClass.getPseudoClass("prefix");
    private static final PseudoClass SUFFIX = PseudoClass.getPseudoClass("suffix");
    private static final PseudoClass TRAILING = PseudoClass.getPseudoClass("trailing");

}
