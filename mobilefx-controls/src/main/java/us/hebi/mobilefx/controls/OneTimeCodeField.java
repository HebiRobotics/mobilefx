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
 * OneTimeCodeField: a box per digit ("box", :filled once it has one, :current where the next goes) of a code sent by
 * message, as the six boxes of Apple's two-factor sign-in. Neither UIKit nor Compose ships one. The boxes show one
 * text field over them, so typing, pasting, and the system keyboard work as in any field. The keyboard is the number
 * pad with the one-time code that iOS and Android offer from a message ({@link InputTraits.KeyboardType#ONE_TIME_CODE}). A
 * digit goes after the last one, and backspace removes the last one. A whole code pasted or filled in replaces the
 * digits. A filled field calls {@link #onCompleteProperty}. :invalid marks a wrong code until the next edit, with the
 * {@link #problemProperty} under the boxes to say what is wrong.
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
        // Focus only on a tap. A focused field at start would open the keyboard.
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
     * The field the boxes show, for its focus and listeners
     */
    public TextField getEditor() {
        return field;
    }

    /**
     * The digits typed so far, at most {@link #getLength} of them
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
     * The number of digits and boxes, 6 by default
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
     * Called when the last box is filled, by typing or a whole code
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
     * Whether the code was wrong, the pseudo-class :invalid until the next edit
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
     * What is wrong with the input, empty or null if nothing. It is also the field's accessible help while there is
     * one, and the app's help comes back after.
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

    // a screen reader gets the field with the code, not each box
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

    // The boxes in the middle with the field over them and the problem under them. The caret is in the box the next
    // digit goes into.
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

    // Digits only, after the last one, as many as there are boxes. A whole code replaces them.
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
    private String help; // the app's accessible help on the field, back when the problem clears
    private boolean writingHelp;

    private static final int DEFAULT_LENGTH = 6;
    private static final PseudoClass FILLED = PseudoClass.getPseudoClass("filled");
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");
    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");

}
