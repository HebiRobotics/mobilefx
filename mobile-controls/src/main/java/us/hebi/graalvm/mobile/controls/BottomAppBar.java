package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.util.ArrayList;
import java.util.List;

/**
 * Up to four actions of a page at the bottom, in place of the tab bar ({@link Page#setBottomBar}).
 * Material 3's bottom app bar on Android, the actions at the start and the page's FAB inset at the
 * end; a UIToolbar on iOS, the actions spread over the bar and the FAB's action as the last one. The
 * row ("items") carries the bar's height, the bar's own padding is the shell's safe area on Android.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class BottomAppBar extends StackPane {

    public BottomAppBar(Node... actions) {
        getStyleClass().add("bottom-app-bar");
        items.getStyleClass().add("items");
        // only what the theme draws of it, the page takes the touches beside and below UIToolbar's discs
        setPickOnBounds(false);
        items.setPickOnBounds(false);
        getChildren().add(items);
        this.actions.addAll(List.of(actions));
        rebuild();
    }

    // the FAB and its iOS twin at the end, the shell shows one of them
    void setFab(FloatingActionButton fab) {
        this.fab = fab;
        rebuild();
    }

    /**
     * @param spread true for UIToolbar's flexible spaces between the items, false for Material's
     *               actions at the start and the FAB at the end
     */
    void arrange(boolean spread) {
        if (this.spread != spread) {
            this.spread = spread;
            rebuild();
        }
    }

    private void rebuild() {
        var children = new ArrayList<Node>();
        for (Node action : actions) {
            if (spread && !children.isEmpty()) {
                children.add(space());
            }
            children.add(action);
        }
        if (fab != null) {
            children.add(space());
            children.add(fab);
            children.add(fab.toolbarButton());
        }
        items.getChildren().setAll(children);
    }

    private static Region space() {
        var space = new Region();
        space.setPickOnBounds(false);
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    private final HBox items = new HBox();
    private final List<Node> actions = new ArrayList<>();
    private FloatingActionButton fab;
    private boolean spread;

}
