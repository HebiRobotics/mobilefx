package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Arrays;

/**
 * A narrow strip with the titles of the sections at the trailing edge of a list. A tap or a drag along the strip picks
 * the section under the finger, with a selection haptic for each new section.
 * <p>
 * The app places the strip on top of the trailing edge of the list, e.g., in a StackPane with CENTER_RIGHT. The strip
 * has the style class "section-index", and the titles are labels with the style class "title".
 * <p>
 * Similar to the section index of UITableView (sectionIndexTitles) in UIKit. Android does not have such a strip, so
 * there it works like on iOS, but with the font and colors of Material.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SectionIndex extends VBox {

    public SectionIndex() {
        this(new String[0]);
    }

    public SectionIndex(String... titles) {
        getStyleClass().add("section-index");
        // as tall as the titles, so a StackPane can center it at the edge of the list
        setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
        this.titles.addListener((ListChangeListener<String>) change -> getChildren().setAll(this.titles.stream().map(title -> {
            var label = new Label(title);
            label.getStyleClass().add("title");
            return label;
        }).toList()));
        this.titles.setAll(titles);
        Scrolling.claimDrags(this);
        Drag.install(this, new Drag.DragListener() {
            @Override
            public void onPressed(Point2D local) {
                picked = -1;
                pick(local.getY());
            }

            @Override
            public void onDragged(Point2D local) {
                pick(local.getY());
            }

            @Override
            public void onReleased() {
            }
        });
    }

    /**
     * Creates an index with the texts of the headers as the titles. Picking a title scrolls the pane until the header
     * is at the top.
     */
    public SectionIndex(ScrollPane scroll, ListSection... sections) {
        this(Arrays.stream(sections).map(ListSection::getText).toArray(String[]::new));
        setOnAction(event -> scrollToTop(scroll, sections[getSelectedIndex()]));
    }

    /**
     * The titles from top to bottom. They should be short, like the letters in UITableView.
     */
    public final ObservableList<String> getTitles() {
        return titles;
    }

    /**
     * The index of the title that was picked last, or -1 if none has been picked yet
     */
    public final ReadOnlyIntegerProperty selectedIndexProperty() {
        return selectedIndex.getReadOnlyProperty();
    }

    public final int getSelectedIndex() {
        return selectedIndex.get();
    }

    /**
     * Called for a tap and for each new title under a dragging finger. {@link #selectedIndexProperty} has already
     * changed at this point.
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public final EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public final void setOnAction(EventHandler<ActionEvent> value) {
        onAction.set(value);
    }

    // the title at the height of the finger, or the first or last title if the finger is above or below the strip
    private void pick(double y) {
        var children = getChildren();
        if (children.isEmpty()) {
            return;
        }
        int index = children.size() - 1;
        for (int i = 0; i < children.size(); i++) {
            var bounds = children.get(i).getBoundsInParent();
            if (y < bounds.getMaxY()) {
                index = i;
                break;
            }
        }
        if (index == picked) {
            return;
        }
        picked = index;
        selectedIndex.set(index);
        MobileTheme.playHaptic(MobileTheme.Haptic.SELECTION);
        fireEvent(new ActionEvent());
    }

    private static void scrollToTop(ScrollPane scroll, Node header) {
        var content = scroll.getContent();
        double range = content.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        if (range <= 0 || header.getParent() == null) {
            return;
        }
        // uses the resting place, because a pinned header moves along at the top
        double top = content.sceneToLocal(header.getParent().localToScene(0, header.getLayoutY())).getY();
        scroll.setVvalue(Math.max(0, Math.min(range, top)) / range);
    }

    private final ObservableList<String> titles = FXCollections.observableArrayList();
    private final ReadOnlyIntegerWrapper selectedIndex = new ReadOnlyIntegerWrapper(this, "selectedIndex", -1);
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>(this, "onAction") {
        @Override
        protected void invalidated() {
            setEventHandler(ActionEvent.ACTION, get());
        }
    };
    // the last title picked during the current touch, so each new title only counts once
    private int picked = -1;

}
