package us.hebi.mobilefx.controls;

import javafx.beans.property.ReadOnlyProperty;
import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.control.Accordion;
import javafx.scene.control.SkinBase;
import javafx.scene.control.TitledPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;

/**
 * Accordion as a column of expandable sections ({@link DisclosureTitledPaneSkin}), each as tall as it is open. So the
 * column grows and shrinks with them inside a scrolling page, while the stock skin fills a fixed height with the open
 * one. Opening a section closes the one that was open, as the stock skin does. The expanded pane tells which.
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = Accordion.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class DisclosureAccordionSkin extends SkinBase<Accordion> {

    public DisclosureAccordionSkin(Accordion control) {
        super(control);
        updatePanes();
        registerListChangeListener(control.getPanes(), change -> updatePanes());
    }

    @Override
    public void dispose() {
        watched.forEach(pane -> pane.expandedProperty().removeListener(onExpanded));
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (Node pane : getChildren()) {
            width = Math.max(width, pane.prefWidth(-1));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double inner = width < 0 ? -1 : width - leftInset - rightInset;
        double height = 0;
        for (Node pane : getChildren()) {
            height += snapSizeY(pane.prefHeight(inner));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        for (Node pane : getChildren()) {
            double paneHeight = snapSizeY(pane.prefHeight(width));
            pane.resizeRelocate(x, y, width, paneHeight);
            y += paneHeight;
        }
    }

    // only the expanded pane starts open, as in the stock skin
    private void updatePanes() {
        watched.forEach(pane -> pane.expandedProperty().removeListener(onExpanded));
        watched.clear();
        for (TitledPane pane : getSkinnable().getPanes()) {
            pane.setExpanded(pane == getSkinnable().getExpandedPane());
            pane.expandedProperty().addListener(onExpanded);
            watched.add(pane);
        }
        getChildren().setAll(watched);
    }

    private void onExpandedChanged(TitledPane pane, boolean expanded) {
        var accordion = getSkinnable();
        var open = accordion.getExpandedPane();
        if (expanded) {
            if (open != null && open != pane) {
                open.setExpanded(false);
            }
            accordion.setExpandedPane(pane);
        } else if (open == pane) {
            accordion.setExpandedPane(null);
        }
    }

    private final List<TitledPane> watched = new ArrayList<>();
    private final ChangeListener<Boolean> onExpanded = (obs, was, expanded) -> {
        onExpandedChanged((TitledPane) ((ReadOnlyProperty<?>) obs).getBean(), expanded);
    };

}
