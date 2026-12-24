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
 * FormField after Compose's TextField with its label, slots, and supporting text: a labeled text field with its
 * problem underneath, such as a malformed address. The slots sit inside its outline: an icon before the text, a node
 * such as an IconButton after it, and a prefix and suffix. Under the field are a supporting text, replaced by the
 * problem while there is one, and a counter of its characters. A prompt text in the empty field, as Compose's
 * placeholder and UITextField's, replaces the label as its prompt. {@link #secure()} makes a field for a password
 * with Compose's eye button that shows it. {@link #multiline()} makes one for text over several lines.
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
        // a screen reader reads the label as the field's label, not once more before it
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
        // consumed as TextField consumes Enter for its own onAction. The form fires its own, as ComboBox does for its
        // editor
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
        // whole, and the text shrinks instead, as Compose's OutlinedTextField measures them first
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
     * A field for a password, masked until the eye button after it shows the text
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
     * A field for text over several lines, as Compose's TextField without singleLine. On iOS it is a UITextView in
     * UITextField's rounded rect. It has one row until its text grows it, without a limit until {@link #setMaxRows}
     */
    public static FormField multiline() {
        var form = new FormField(new TextArea());
        form.updateRows();
        return form;
    }

    /**
     * The field inside: a TextField, a PasswordField for {@link #secure()}, or a TextArea for {@link #multiline()}
     */
    public TextInputControl getEditor() {
        return field;
    }

    /**
     * The label above the field, which is also its prompt when there is no prompt text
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
     * A hint in the empty field, such as an example of the input. Empty or null shows the label there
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
     * The field's text as typed
     */
    public final StringProperty textProperty() {
        return field.textProperty();
    }

    /**
     * The field's text as typed, empty for none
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
     * Right before the input, such as a currency, empty or null for none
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
     * Right after the input, such as a unit, empty or null for none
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
     * Caps the input at that many characters, shown by a counter under the field, such as "3/10". 0 for no cap
     * and no counter.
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
     * The rows a multiline field shows even with less text, as Compose's minLines, 1 by default. It wins over a lower
     * max rows. A single-line field ignores it. The form owns its area's rows, so this replaces the area's pref row
     * count.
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
     * The rows a multiline field grows to with its text before it scrolls, as Compose's maxLines. Integer.MAX_VALUE
     * for no limit, the default. A single-line field ignores it. The form owns its area's rows, so this replaces
     * InputTraits.setMaxRows on it.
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

    // Compose's validateMinMaxLines without its min <= max, as the minimum wins here
    private static int requireRows(int rows, String which) {
        if (rows < 1) {
            throw new IllegalArgumentException(which + " rows " + rows + " must be at least 1");
        }
        return rows;
    }

    /**
     * What is wrong with the input, empty or null if nothing. While set it is also the field's accessible help,
     * and the app's help comes back after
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

    // Material's floating label is the prompt, so with a prompt text the skin floats the label instead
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

    // the area's skin lets the pref row count win over a lower max
    private void updateRows() {
        if (field instanceof TextArea area) {
            area.setPrefRowCount(getMinRows());
            InputTraits.setMaxRows(area, getMaxRows());
        }
    }

    // the box draws the outline while a slot shows, and its pseudo-classes tell which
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
        // Compose's calculateVerticalPosition puts a prefix and a suffix without singleLine on the text's first line.
        // The icons stay in the middle (androidx 0fdef378, material3/internal/TextFieldImpl.kt:1260-1291, 1867-1909)
        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            if (field instanceof TextArea) {
                double baseline = field.getLayoutY() + field.getBaselineOffset();
                for (Label affix : List.of(prefix, suffix)) {
                    // a translate, since moving the layout position again would request the next layout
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
    private String help; // the app's accessible help on the field, restored when the problem clears
    private boolean writingHelp;

    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");
    private static final PseudoClass NAMED = PseudoClass.getPseudoClass("named");
    private static final PseudoClass SLOTS = PseudoClass.getPseudoClass("slots");
    private static final PseudoClass LEADING = PseudoClass.getPseudoClass("leading");
    private static final PseudoClass PREFIX = PseudoClass.getPseudoClass("prefix");
    private static final PseudoClass SUFFIX = PseudoClass.getPseudoClass("suffix");
    private static final PseudoClass TRAILING = PseudoClass.getPseudoClass("trailing");

}
