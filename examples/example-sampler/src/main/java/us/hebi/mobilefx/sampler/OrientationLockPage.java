package us.hebi.mobilefx.sampler;

import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.OrientationLock;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;

/**
 * Pages locked to landscape that push each other, and a cover locked to portrait
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class OrientationLockPage {

    // the pages push each other, and going from landscape to landscape must not turn the screen through portrait
    static Shell create() {
        var shell = new Shell();
        shell.addTab("Landscape", Icons.CHECK, createLandscapePage(shell, false));
        return shell;
    }

    // a landscape page that can push another one with the screen kept on or not, and open a cover locked to portrait
    private static Page createLandscapePage(Shell shell, boolean screenOn) {
        var push = ListItem.disclosure(screenOn ? "Push a landscape page" : "Push a landscape page with the screen on",
                () -> shell.push(createLandscapePage(shell, !screenOn)));
        var cover = new ListItem("Open a portrait cover");
        cover.setOnAction(event -> showPortraitCover(MobileRoot.of(shell)));
        var page = new Page(screenOn ? "Screen on" : "Landscape", new VBox(push, cover));
        page.setOrientationLock(OrientationLock.LANDSCAPE);
        page.setKeepScreenOn(screenOn);
        return page;
    }

    private static void showPortraitCover(MobileRoot root) {
        var close = new Button("Close");
        close.getStyleClass().add(Styles.FLAT);
        var page = new Page("Portrait", new VBox());
        page.setOrientationLock(OrientationLock.PORTRAIT);
        page.getTopAppBar().getActions().setAll(close);
        var cover = new Shell(page);
        close.setOnAction(event -> root.hideFullScreen(cover));
        root.showFullScreen(cover);
    }

    private OrientationLockPage() {
    }

}
