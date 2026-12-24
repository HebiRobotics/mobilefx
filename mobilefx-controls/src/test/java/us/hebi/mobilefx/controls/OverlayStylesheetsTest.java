package us.hebi.mobilefx.controls;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A sheet and a snackbar that are shown from inside a shell use the app stylesheet of the shell, without adding one
 * that they already have. They drop it when they are shown from outside the shell.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class OverlayStylesheetsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void sheetTakesTheStylesheetOfTheShell() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var from = new Label("From");
            var root = root(from);
            var inSheet = label();
            var sheet = new BottomSheet("Sheet").add(inSheet);
            sheet.show(from);
            root.applyCss();
            assertEquals(new Insets(7), inSheet.getPadding());
            sheet.hide();
        });
    }

    @FxTest
    public void snackbarTakesTheStylesheetOfTheShell() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var from = new Label("From");
            var root = root(from);
            var snackbar = new Snackbar("Saved");
            snackbar.getStyleClass().add("app-label");
            snackbar.show(from);
            root.applyCss();
            assertEquals(new Insets(7), snackbar.getPadding());
            assertEquals(List.of(STYLESHEET), snackbar.getStylesheets());
            snackbar.hide();

            snackbar.show(root);
            root.applyCss();
            assertNotEquals(new Insets(7), snackbar.getPadding(), "not from outside the shell");
            assertEquals(List.of(), snackbar.getStylesheets());
            snackbar.hide();

            snackbar.getStylesheets().add(STYLESHEET);
            snackbar.show(from);
            assertEquals(List.of(STYLESHEET), snackbar.getStylesheets(), "once");
            snackbar.hide();
        });
    }

    private static MobileRoot root(Label from) {
        var shell = new Shell();
        shell.getStylesheets().add(STYLESHEET);
        shell.addTab("Tab", Icons.WARNING, new Page("Page", from));
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 600);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        return root;
    }

    private static Label label() {
        var label = new Label("Text");
        label.getStyleClass().add("app-label");
        return label;
    }

    private static final String STYLESHEET = OverlayStylesheetsTest.class.getResource("overlay-stylesheets.css").toExternalForm();

}
