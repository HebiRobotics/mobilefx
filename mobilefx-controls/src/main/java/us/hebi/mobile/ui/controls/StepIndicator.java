package us.hebi.mobile.ui.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * StepIndicator: the steps of a wizard in a row, after the horizontal stepper of Material Design 1 and 2 with its
 * labels under the circles; M3 and UIKit have none. Each step is a numbered circle ("circle"), with a check once it
 * is :done and filled while it is :current, joined to the next by a line ("line", :done once the step after it is
 * reached), and an optional name under it ("name"). A screen reader says "Step 2 of 4" and the step's name.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@DefaultProperty("steps")
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class StepIndicator extends Region {

    public StepIndicator() {
        getStyleClass().add("step-indicator");
        setAccessibleRole(AccessibleRole.TEXT);
        steps.addListener((ListChangeListener<String>) change -> rebuild());
    }

    /**
     * @param names of the steps, an empty one for a step without a label
     */
    public StepIndicator(String... names) {
        this();
        steps.setAll(names);
    }

    /**
     * Steps without labels
     */
    public StepIndicator(int count) {
        this();
        steps.setAll(Collections.nCopies(count, ""));
    }

    /**
     * The names of the steps in order, an empty one for a step without a label
     */
    public final ObservableList<String> getSteps() {
        return steps;
    }

    /**
     * The step the user is on from 0, the ones before it done, the number of steps once all are done
     */
    public final IntegerProperty currentStepProperty() {
        return currentStep;
    }

    public final int getCurrentStep() {
        return currentStep.get();
    }

    public final void setCurrentStep(int value) {
        currentStep.set(value);
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.TEXT && getAccessibleText() == null && !steps.isEmpty()) {
            int step = Math.max(0, Math.min(steps.size() - 1, getCurrentStep()));
            String position = Strings.format("step.position", step + 1, steps.size());
            String name = steps.get(step);
            return name == null || name.isEmpty() ? position : position + ", " + name;
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    protected double computePrefWidth(double height) {
        double column = 0;
        for (int i = 0; i < circles.size(); i++) {
            double label = labels.get(i).isVisible() ? labels.get(i).prefWidth(-1) : 0;
            column = Math.max(column, Math.max(Skins.width(circles.get(i)), label));
        }
        return snappedLeftInset() + circles.size() * column + snappedRightInset();
    }

    @Override
    protected double computePrefHeight(double width) {
        double column = (width - snappedLeftInset() - snappedRightInset()) / Math.max(1, circles.size());
        double label = 0;
        double circle = 0;
        for (int i = 0; i < circles.size(); i++) {
            circle = Math.max(circle, Skins.height(circles.get(i)));
            if (labels.get(i).isVisible()) {
                label = Math.max(label, labels.get(i).prefHeight(width < 0 ? -1 : column));
            }
        }
        return snappedTopInset() + circle + label + snappedBottomInset();
    }

    // a column of equal width per step with the circle at the top in its middle and the label under it, the lines
    // from circle to circle
    @Override
    protected void layoutChildren() {
        int count = circles.size();
        if (count == 0) {
            return;
        }
        double left = snappedLeftInset();
        double top = snappedTopInset();
        double column = (getWidth() - left - snappedRightInset()) / count;
        double circleHeight = 0;
        for (Region circle : circles) {
            circleHeight = Math.max(circleHeight, Skins.height(circle));
        }
        for (int i = 0; i < count; i++) {
            var circle = circles.get(i);
            double width = Skins.width(circle);
            double height = Skins.height(circle);
            double centerX = left + (i + 0.5) * column;
            circle.resizeRelocate(snapPositionX(centerX - width / 2), snapPositionY(top + (circleHeight - height) / 2),
                    snapSizeX(width), snapSizeY(height));
            var label = labels.get(i);
            double labelHeight = label.prefHeight(column);
            label.resizeRelocate(snapPositionX(left + i * column), snapPositionY(top + circleHeight), snapSizeX(column), snapSizeY(labelHeight));
            if (i < lines.size()) {
                var line = lines.get(i);
                double from = centerX + width / 2;
                double to = left + (i + 1.5) * column - Skins.width(circles.get(i + 1)) / 2;
                double lineHeight = Skins.height(line);
                line.resizeRelocate(snapPositionX(from), snapPositionY(top + (circleHeight - lineHeight) / 2),
                        snapSizeX(Math.max(0, to - from)), snapSizeY(lineHeight));
            }
        }
    }

    private void rebuild() {
        circles.clear();
        labels.clear();
        lines.clear();
        var children = new ArrayList<Node>();
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) {
                var line = new Region();
                line.getStyleClass().add("line");
                lines.add(line);
                children.add(line);
            }
            var number = new Label(String.valueOf(i + 1));
            number.getStyleClass().addAll("number", TextRole.CAPTION.getStyleClass());
            var check = Icons.CHECK.create();
            var circle = new StackPane(number, check);
            circle.getStyleClass().add("circle");
            circles.add(circle);
            var label = new Label(steps.get(i));
            label.getStyleClass().addAll("name", TextRole.CAPTION.getStyleClass());
            label.setWrapText(true);
            boolean named = steps.get(i) != null && !steps.get(i).isEmpty();
            label.setVisible(named);
            labels.add(label);
            children.add(circle);
            children.add(label);
        }
        getChildren().setAll(children);
        update();
    }

    private void update() {
        int current = getCurrentStep();
        for (int i = 0; i < circles.size(); i++) {
            var circle = circles.get(i);
            boolean done = i < current;
            for (Node node : List.of(circle, labels.get(i))) {
                node.pseudoClassStateChanged(DONE, done);
                node.pseudoClassStateChanged(CURRENT, i == current);
            }
            circle.getChildren().get(0).setVisible(!done);
            circle.getChildren().get(1).setVisible(done);
        }
        for (int i = 0; i < lines.size(); i++) {
            lines.get(i).pseudoClassStateChanged(DONE, i + 1 <= current);
        }
    }

    private final ObservableList<String> steps = FXCollections.observableArrayList();
    private final List<StackPane> circles = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final List<Region> lines = new ArrayList<>();
    private final IntegerProperty currentStep = new SimpleIntegerProperty(this, "currentStep") {
        @Override
        protected void invalidated() {
            update();
        }
    };

    private static final PseudoClass DONE = PseudoClass.getPseudoClass("done");
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");

}
