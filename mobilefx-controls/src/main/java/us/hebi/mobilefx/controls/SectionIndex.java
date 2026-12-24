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
 * SectionIndex as UITableView's section index (sectionIndexTitles) on iOS. It is a narrow strip of the sections'
 * titles at the trailing edge of a list. A tap or a drag along it picks the section under the finger, with a
 * selection haptic for each new one. Android has no such strip, so there it copies the iOS idiom in Material's type
 * and color. The app places it over the list's trailing edge, such as in a StackPane at CENTER_RIGHT. It has the
 * style class section-index, and the titles are labels with the style class title.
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
        // as tall as its titles, at the middle of the list's edge where the app's StackPane centers it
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
     * Jumps the pane to each section's header at its top, with the headers' texts as the titles
     */
    public SectionIndex(ScrollPane scroll, ListSection... sections) {
        this(Arrays.stream(sections).map(ListSection::getText).toArray(String[]::new));
        setOnAction(event -> scrollToTop(scroll, sections[getSelectedIndex()]));
    }

    /**
     * The titles from top to bottom, short ones as UITableView's letters
     */
    public final ObservableList<String> getTitles() {
        return titles;
    }

    /**
     * The title the finger picked last, -1 before the first
     */
    public final ReadOnlyIntegerProperty selectedIndexProperty() {
        return selectedIndex.getReadOnlyProperty();
    }

    public final int getSelectedIndex() {
        return selectedIndex.get();
    }

    /**
     * Runs for a tap and for each new title under a dragging finger, after {@link #selectedIndexProperty} changed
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

    // the title at the finger's height, or the nearest end's above or below the strip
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
        // at its resting place, as a pinned header moves along at the top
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
    // during one touch, so each new title counts once
    private int picked = -1;

}
