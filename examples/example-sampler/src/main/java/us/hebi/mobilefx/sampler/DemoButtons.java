package us.hebi.mobilefx.sampler;

import javafx.beans.InvalidationListener;
import javafx.scene.Node;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.TopAppBar;

import java.util.function.Consumer;

/**
 * The close, appearance, and info buttons in the bars of an open demo
 *
 * @author Florian Enner
 * @since 24 Dec 2026
 */
public final class DemoButtons {

    // Adds the buttons that every demo needs. iOS has no system back action, so the first page of each tab gets a close
    // button at the start of the top bar. If the bar has a drawer or sidebar button there, or may get one in a wide
    // shell, the close button is pinned among the actions instead, and the other actions move into the overflow menu.
    // The appearance button and the info button come last. The info button shows the description of the demo and a few
    // switches.
    static void addButtons(Shell shell, Runnable close, Consumer<Node> info) {
        boolean pinned = shell.getProperties().containsKey(CLOSE_PINNED);
        shell.currentPageProperty().addListener((obs, old, page) -> addButtonsTo(shell, page, close, info, pinned));
        addButtonsTo(shell, shell.getCurrentPage(), close, info, pinned);
    }

    // For demos with a button at the start of the top bar on the first pages. This is the menu button of the drawer, or
    // the button that shows the sidebar of an iPad in a shell that is wider than a phone.
    static Shell pinCloseButton(Shell shell) {
        shell.getProperties().put(CLOSE_PINNED, true);
        return shell;
    }

    private static void addButtonsTo(Shell shell, Page page, Runnable close, Consumer<Node> info, boolean pinned) {
        if (page == null) {
            return;
        }
        var bar = page.getTopAppBar();
        var navigation = bar.getNavigationIcon();
        boolean closes = navigation != null && navigation.getStyleClass().contains(CLOSE)
                || bar.getActions().stream().anyMatch(action -> action.getStyleClass().contains(CLOSE));
        if (closes || navigation != null && navigation.getStyleClass().contains("back-button")) {
            return;
        }
        var button = new IconButton(Icons.CLOSE, close);
        button.getStyleClass().add(CLOSE);
        if (pinned) {
            TopAppBar.setPinned(button, true);
            InvalidationListener place = obs -> placeClose(shell, bar, button);
            shell.widthClassProperty().addListener(place);
            bar.navigationIconProperty().addListener(place);
            placeClose(shell, bar, button);
        } else if (navigation == null) {
            bar.setNavigationIcon(button);
        } else {
            TopAppBar.setPinned(button, true);
            bar.getActions().add(button);
        }
        var about = new IconButton(Icons.INFO, info::accept);
        about.getStyleClass().add(INFO);
        bar.getActions().addAll(AppearanceButton.create(), about);
    }

    // at the start of the bar on a phone if that place is free, otherwise before the other buttons of the sampler
    private static void placeClose(Shell shell, TopAppBar bar, Node button) {
        var navigation = bar.getNavigationIcon();
        if (shell.getWidthClass() == Shell.WidthClass.COMPACT && (navigation == null || navigation == button)) {
            bar.getActions().remove(button);
            bar.setNavigationIcon(button);
            return;
        }
        if (navigation == button) {
            // the listener calls this method again, which adds the button to the actions
            bar.setNavigationIcon(null);
        } else if (!bar.getActions().contains(button)) {
            // before the appearance button if the bar already has it
            var actions = bar.getActions();
            int look = actions.indexOf(bar.lookup("." + AppearanceButton.STYLE_CLASS));
            actions.add(look < 0 ? actions.size() : look, button);
        }
    }

    /**
     * Shows the description and the switches of the demo that contains the node. This is meant for a button in demos
     * that hide the top bar.
     */
    @SuppressWarnings("unchecked")
    public static void showInfo(Node from) {
        for (Node node = from; node != null; node = node.getParent()) {
            if (node.getProperties().get(SHOW_INFO) instanceof Consumer<?> info) {
                ((Consumer<Node>) info).accept(from);
                return;
            }
        }
    }

    private static final String CLOSE = "close-button";
    static final String INFO = "info-button";
    static final String SHOW_INFO = "sampler-show-info";
    private static final String CLOSE_PINNED = "sampler-close-pinned";

    private DemoButtons() {
    }

}
