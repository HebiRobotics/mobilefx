package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * One screen: its own app bar plus content. The shell shows one page per tab at a time and keeps
 * the pushed ones in a stack, so a page is built once and shown many times.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public abstract class Page {

    protected Page(String title) {
        topBar = new TopBar(title);
    }

    public TopBar getTopBar() {
        return topBar;
    }

    public abstract Node getContent();

    public FloatingActionButton getFab() {
        return fab;
    }

    /**
     * The page's main action, which the shell shows over the bottom right of the content or in the
     * bottom bar on Android and in the top bar or the bottom bar on iOS. Set before the page shows.
     */
    public void setFab(FloatingActionButton fab) {
        this.fab = fab;
    }

    public BottomAppBar getBottomBar() {
        return bottomBar;
    }

    /**
     * A bar of actions in place of the tab bar while the page shows. Set before the page shows.
     */
    public void setBottomBar(BottomAppBar bottomBar) {
        this.bottomBar = bottomBar;
    }

    /**
     * @return true if the page consumed back itself, e.g. to leave selection mode
     */
    public boolean onBack() {
        return false;
    }

    /**
     * @return true to hide the tab bar while the page shows, e.g. the controller
     */
    public boolean isFullScreen() {
        return false;
    }

    public void onShow() {
    }

    public void onHide() {
    }

    /**
     * [px] how far the shell's bar floats over the bottom of the content, as UIKit's adjustedContentInset. A
     * ScrollPane or ListView as the content shows under the bar and scrolls its end clear of it, other content
     * ends above the bar.
     */
    public double getContentInset() {
        return contentInset;
    }

    void setContentInset(double contentInset) {
        this.contentInset = contentInset;
    }

    // of the page whose content the scroller is, 0 for any other
    static double contentInset(Node scroller) {
        return scroller.getProperties().get(Page.class) instanceof Page page ? page.contentInset : 0;
    }

    /**
     * The content of a single column page, centered at a readable width on tablets, where full width
     * rows put the name and its value far apart. Goes into the page's ScrollPane.
     */
    protected static Region column(Region content) {
        content.setMaxWidth(COLUMN_WIDTH);
        var column = new StackPane(content);
        column.setAlignment(Pos.TOP_CENTER);
        return column;
    }

    /**
     * Name for the harness and logs, e.g. 'devices' or 'module'
     */
    public String getName() {
        return getClass().getSimpleName().replace("Page", "").toLowerCase();
    }

    private final TopBar topBar;
    private FloatingActionButton fab;
    private BottomAppBar bottomBar;
    private double contentInset;

    public static final double COLUMN_WIDTH = 720;

}
