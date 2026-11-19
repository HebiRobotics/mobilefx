package us.hebi.mobilefx.sampler;

import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.ScreenOrientation;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;

/**
 * Pages locked to landscape that push each other, and a cover locked to portrait
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class OrientationLockPage {

    // pages locked to landscape that push each other, so landscape to landscape does not turn through portrait
    static Shell create() {
        var shell = new Shell();
        shell.addTab("Landscape", Icons.CHECK, landscapePage(shell, false));
        return shell;
    }

    // the other one pushes with the screen on or off, and a cover locked to portrait opens over it
    private static Page landscapePage(Shell shell, boolean screenOn) {
        var push = ListItem.disclosure(screenOn ? "Push a landscape page" : "Push a landscape page with the screen on",
                () -> shell.push(landscapePage(shell, !screenOn)));
        var cover = new ListItem("Open a portrait cover");
        cover.setOnAction(event -> portraitCover(MobileRoot.of(shell)));
        var page = new Page(screenOn ? "Screen on" : "Landscape", new VBox(push, cover));
        page.setOrientationLock(ScreenOrientation.LANDSCAPE);
        page.setKeepScreenOn(screenOn);
        return page;
    }

    private static void portraitCover(MobileRoot root) {
        var close = new Button("Close");
        close.getStyleClass().add(Styles.FLAT);
        var page = new Page("Portrait", new VBox());
        page.setOrientationLock(ScreenOrientation.PORTRAIT);
        page.getTopAppBar().getActions().setAll(close);
        var cover = new Shell(page);
        close.setOnAction(event -> root.hideFullScreen(cover));
        root.showFullScreen(cover);
    }

    private OrientationLockPage() {
    }

}
