package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The title of the bar wraps to two lines at the largest font scale of Android, as in TopAppBar in Compose on the S20
 * at 2.0. For "Module settings" at 35 sp the bar grows, and its 40 dp icon buttons keep their size.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public class TopAppBarTitleWrapTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void titleWrapsAndTheContentStaysBelow() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var shell = shell(new Page("Module settings", content));
            var bar = shell.getCurrentPage().getTopAppBar();
            var title = (Label) bar.lookup(".title");
            assertEquals("Module settings", shown(title), "whole");
            assertTrue(title.getHeight() > 64, "on two lines: " + title.getHeight());
            assertTrue(Nodes.getSceneBounds(bar).getMaxY() >= Nodes.getSceneBounds(title).getMaxY() - 0.5, "the bar grew for it");
            assertTrue(Nodes.getSceneBounds(content).getMinY() >= Nodes.getSceneBounds(bar).getMaxY() - 0.5, "the content below the bar");
        });
    }

    // cut after the second line, so a long title leaves room for the page
    @FxTest
    public void twoLinesAtMost() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(new Page("Module settings of the arm on the left side of the robot", new StackPane()));
            var title = (Label) shell.getCurrentPage().getTopAppBar().lookup(".title");
            var twoLines = new Text("1\n2");
            twoLines.setFont(title.getFont());
            twoLines.setBoundsType(TextBoundsType.LOGICAL_VERTICAL_CENTER);
            assertEquals(twoLines.getLayoutBounds().getHeight(), title.getHeight() - title.snappedTopInset() - title.snappedBottomInset(), 1);
            assertTrue(shown(title).endsWith("..."), shown(title));
        });
    }

    // with a subtitle the title stays on one line and is cut at the end
    @FxTest
    public void oneLineAboveASubtitle() {
        FxTestToolkit.runAndWait(() -> {
            var page = new Page("HEBI Support", new StackPane());
            page.getTopAppBar().setSubtitle("Online");
            var title = (Label) shell(page).getCurrentPage().getTopAppBar().lookup(".title");
            assertFalse(title.isWrapText());
            assertTrue(shown(title).startsWith("HEBI S"), shown(title));
        });
    }

    private static Shell shell(Page page) {
        page.getTopAppBar().setNavigationIcon(new IconButton(Icons.ARROW_BACK, () -> {
        }));
        page.getTopAppBar().getOverflowItems().add(new MenuItem("Refresh"));
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 360, 800);
        scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, 2));
        scene.getPreferences().setReducedMotion(true);
        for (int pass = 0; pass < 2; pass++) {
            root.applyCss();
            root.layout();
        }
        return shell;
    }

    private static String shown(Label label) {
        return ((Text) label.lookup(".text")).getText();
    }

}
