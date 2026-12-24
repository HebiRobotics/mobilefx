package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAttribute;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.shape.Path;
import javafx.scene.text.TextAlignment;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;

/**
 * Input for a code that is sent by message, with one box per digit. The boxes show the text of a single text field on
 * top of them, so typing, pasting, and the system keyboard work like in any other field. The keyboard is the number
 * pad, and iOS and Android offer the code from the message (see {@link InputTraits.KeyboardType#ONE_TIME_CODE}).
 * <p>
 * New digits are always added at the end, and backspace removes the last digit. Pasting or filling in a whole code
 * replaces the existing digits. {@link #onCompleteProperty} is called once all boxes are filled.
 * {@link #problemProperty} shows a message below the boxes and marks the code as wrong until the next edit.
 * <p>
 * The style class of a box is "box", with the pseudo-class :filled if it has a digit and :current if it gets the next
 * digit. The field has the pseudo-class :invalid while the code is wrong.
 * <p>
 * Similar to the six boxes of the two-factor sign-in from Apple. UIKit and Compose do not have a component for this.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class OneTimeCodeField extends Region {

    public OneTimeCodeField() {
        getStyleClass().add("one-time-code-field");
        boxes.getStyleClass().add("boxes");
        boxes.setMouseTransparent(true);
        caret.getStyleClass().add("caret");
        caret.setManaged(false);
        caret.setMouseTransparent(true);
        problem.getStyleClass().addAll("problem", TextRole.FOOTNOTE.getStyleClass());
        problem.setWrapText(true);
        problem.setTextAlignment(TextAlignment.CENTER);
        Nodes.bindShown(problem, problem.textProperty().isNotEmpty());
        field.setTextFormatter(new TextFormatter<String>(this::filter));
        // Focus only on a tap. Otherwise, JavaFX could focus the field when the scene opens. This would not open the
        // keyboard of the phone, see InputTraits.showKeyboard.
        field.setFocusTraversable(false);
        field.accessibleTextProperty().bind(accessibleTextProperty());
        field.textProperty().addListener((obs, old, text) -> {
            setInvalid(false);
            update();
            if (text != null && text.length() == getLength() && !text.equals(old) && getOnComplete() != null) {
                getOnComplete().handle(new ActionEvent(this, this));
            }
        });
        field.accessibleHelpProperty().addListener((obs, old, value) -> {
            if (!writingHelp) {
                help = value;
            }
        });
        field.focusedProperty().addListener(obs -> update());
        field.skinProperty().addListener(obs -> bindCaretBlink());
        InputTraits.setKeyboardType(field, InputTraits.KeyboardType.ONE_TIME_CODE);
        InputTraits.setContentType(field, InputTraits.ContentType.ONE_TIME_CODE);
        getChildren().addAll(boxes, caret, field, problem);
        createBoxes();
    }

    public OneTimeCodeField(int length) {
        this();
        setLength(length);
    }

    /**
     * The text field on top of the boxes, e.g., to request the focus or to add listeners
     */
    public TextField getEditor() {
        return field;
    }

    /**
     * The digits that were entered so far, at most {@link #getLength}
     */
    public final StringProperty codeProperty() {
        return field.textProperty();
    }

    public final String getCode() {
        return field.textProperty().getValueSafe();
    }

    public final void setCode(String value) {
        field.setText(value);
    }

    /**
     * The number of digits and boxes. The default is 6.
     */
    public final IntegerProperty lengthProperty() {
        return length;
    }

    public final int getLength() {
        return length.get();
    }

    public final void setLength(int value) {
        length.set(value);
    }

    /**
     * Called once all boxes are filled, such as after typing the last digit or pasting a whole code
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onCompleteProperty() {
        return onComplete;
    }

    public final EventHandler<ActionEvent> getOnComplete() {
        return onComplete.get();
    }

    public final void setOnComplete(EventHandler<ActionEvent> value) {
        onComplete.set(value);
    }

    /**
     * Whether the code is marked as wrong with the pseudo-class :invalid. The next edit resets this to false, which
     * also removes the problem message.
     */
    public final BooleanProperty invalidProperty() {
        return invalid;
    }

    public final boolean isInvalid() {
        return invalid.get();
    }

    public final void setInvalid(boolean value) {
        invalid.set(value);
    }

    /**
     * The message below the boxes that says what is wrong, null or empty for none. Setting a message also marks the
     * code as invalid. Screen readers read the message as the accessible help of the field. The help that was set by
     * the app returns once the message is gone.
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

    // screen readers get the field with the whole code instead of the separate boxes
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.CHILDREN) {
            return List.of(field);
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    protected double computeMinWidth(double height) {
        return computePrefWidth(height);
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected double computePrefWidth(double height) {
        return snappedLeftInset() + boxes.prefWidth(-1) + snappedRightInset();
    }

    @Override
    protected double computePrefHeight(double width) {
        double problemHeight = problem.isManaged() ? problem.prefHeight(boxes.prefWidth(-1)) : 0;
        return snappedTopInset() + boxes.prefHeight(-1) + problemHeight + snappedBottomInset();
    }

    // The boxes are centered, the field covers them, and the problem is below. The caret is in the box that gets the
    // next digit.
    @Override
    protected void layoutChildren() {
        double width = boxes.prefWidth(-1);
        double height = boxes.prefHeight(-1);
        double x = snappedLeftInset() + Math.max(0, (getWidth() - snappedLeftInset() - snappedRightInset() - width) / 2);
        double y = snappedTopInset();
        boxes.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(width), snapSizeY(height));
        boxes.layout();
        field.resizeRelocate(boxes.getLayoutX(), boxes.getLayoutY(), boxes.getWidth(), boxes.getHeight());
        if (problem.isManaged()) {
            problem.resizeRelocate(boxes.getLayoutX(), snapPositionY(y + height), boxes.getWidth(), snapSizeY(problem.prefHeight(width)));
        }
        int next = getCode().length();
        if (next < boxes.getChildren().size()) {
            var box = boxes.getChildren().get(next);
            double caretWidth = Skins.computeWidth(caret);
            double caretHeight = Skins.computeHeight(caret);
            caret.resizeRelocate(snapPositionX(boxes.getLayoutX() + box.getLayoutX() + (box.getLayoutBounds().getWidth() - caretWidth) / 2),
                    snapPositionY(boxes.getLayoutY() + box.getLayoutY() + (box.getLayoutBounds().getHeight() - caretHeight) / 2),
                    snapSizeX(caretWidth), snapSizeY(caretHeight));
        }
    }

    // Only digits at the end of the code, up to the number of boxes. A whole code replaces the existing digits.
    private TextFormatter.Change filter(TextFormatter.Change change) {
        if (!change.isContentChange()) {
            return change;
        }
        var digits = new StringBuilder();
        for (char c : change.getText().toCharArray()) {
            int digit = Character.digit(c, 10);
            if (digit >= 0) {
                digits.append((char) ('0' + digit));
            }
        }
        int max = getLength();
        int end = change.getControlText().length();
        if (digits.length() >= max) {
            change.setRange(0, end);
            digits.setLength(max);
        } else {
            if (change.getRangeStart() == change.getRangeEnd()) {
                change.setRange(end, end);
            } else if (change.getRangeEnd() - change.getRangeStart() == 1 && digits.isEmpty()) {
                change.setRange(end - 1, end);
            }
            int kept = end - (change.getRangeEnd() - change.getRangeStart());
            digits.setLength(Math.min(digits.length(), Math.max(0, max - kept)));
        }
        change.setText(digits.toString());
        int caret = change.getRangeStart() + digits.length();
        change.selectRange(caret, caret);
        return change;
    }

    private void createBoxes() {
        int count = Math.max(1, getLength());
        var created = new ArrayList<Label>(count);
        for (int i = 0; i < count; i++) {
            var box = new Label();
            box.getStyleClass().addAll("box", TextRole.TITLE_2.getStyleClass());
            created.add(box);
        }
        boxes.getChildren().setAll(created);
        if (getCode().length() > count) {
            setCode(getCode().substring(0, count));
        }
        update();
    }

    private void update() {
        String code = getCode();
        var children = boxes.getChildren();
        for (int i = 0; i < children.size(); i++) {
            var box = (Label) children.get(i);
            box.setText(i < code.length() ? code.substring(i, i + 1) : "");
            box.pseudoClassStateChanged(FILLED, i < code.length());
            box.pseudoClassStateChanged(CURRENT, field.isFocused() && i == code.length());
        }
        caret.setVisible(field.isFocused() && code.length() < children.size());
        requestLayout();
    }

    // The stylesheet hides the caret of the field, but the skin still blinks it. The caret in the box blinks with it.
    private void bindCaretBlink() {
        caret.opacityProperty().unbind();
        if (field.getProperties().get(Caret.class) instanceof Path path) {
            caret.opacityProperty().bind(path.opacityProperty());
        } else {
            caret.setOpacity(1);
        }
    }

    private final TextField field = new TextField();
    private final HBox boxes = new HBox();
    private final Region caret = new Region();
    private final Label problem = new Label();
    private final IntegerProperty length = new SimpleIntegerProperty(this, "length", DEFAULT_LENGTH) {
        @Override
        protected void invalidated() {
            createBoxes();
        }
    };
    private final ObjectProperty<EventHandler<ActionEvent>> onComplete = new SimpleObjectProperty<>(this, "onComplete");
    private final BooleanProperty invalid = new SimpleBooleanProperty(this, "invalid") {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(INVALID, get());
            if (!get()) {
                setProblem(null);
            }
        }
    };
    private final StringProperty problemMessage = new SimpleStringProperty(this, "problem") {
        @Override
        protected void invalidated() {
            problem.setText(get() == null ? "" : get());
            writingHelp = true;
            field.setAccessibleHelp(problem.getText().isEmpty() ? help : problem.getText());
            writingHelp = false;
            if (!problem.getText().isEmpty()) {
                setInvalid(true);
            }
        }
    };
    private String help; // the accessible help set by the app, restored once the problem is gone
    private boolean writingHelp;

    private static final int DEFAULT_LENGTH = 6;
    private static final PseudoClass FILLED = PseudoClass.getPseudoClass("filled");
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");
    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");

}
