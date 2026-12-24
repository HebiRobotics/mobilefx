package us.hebi.mobilefx.controls;

import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet.Detent;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A FAB that is set while its page shows is swapped in place. The view of the page, its content, and a docked sheet
 * stay, and a running page motion goes on. The new FAB is styled in the CSS pass of the next pulse.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class ShellFabSwapTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void swapsInPlaceDuringATabsFade() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var shown = new Page("Second", content);
            shown.setFab(new FloatingActionButton(Icons.ADD, () -> {
            }));
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
            shell.addTab("Second", Icons.REFRESH, shown);
            phone(MobileOs.ANDROID, shell, false);
            shell.lookup("#tab-second").executeAccessibleAction(AccessibleAction.FIRE);
            var view = shown.getTopAppBar().getParent();
            var area = content.getParent();
            var old = shown.getFab();
            assertTrue(view.getScaleX() < 1, "on its way in");

            var fab = new FloatingActionButton(Icons.REFRESH, () -> {
            });
            shown.setFab(fab);
            assertSame(view, shown.getTopAppBar().getParent(), "the same view");
            assertSame(area, content.getParent(), "the content stays where it is");
            assertTrue(view.getScaleX() < 1, "still on its way in");
            assertEquals(2, view.getParent().getChildrenUnmodifiable().size(), "the old tab still fades out");
            assertTrue(isIn(fab, area));
            assertFalse(isIn(old, view), "the old FAB out");
            assertNull(fab.getSkin(), "styled in the pulse");

            layOut(shell);
            assertNotNull(fab.getSkin());
            FxTestToolkit.waitForIdle();
            assertEquals(1, view.getScaleX(), "there");
            assertTrue(isIn(fab, area));
        });
    }

    // the sheet stays docked, so it also keeps its position and its scroll offset
    @FxTest
    public void keepsTheDockedSheet() {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var page = new Page("Map", content);
                var sheet = new BottomSheet("Places");
                for (int i = 0; i < 40; i++) {
                    var row = new Region();
                    row.setMinHeight(60);
                    sheet.getChildren().add(row);
                }
                page.setBottomSheet(sheet.setDetents(Detent.height(120), Detent.LARGE));
                page.setFab(new FloatingActionButton(Icons.ADD, () -> {
                }));
                var shell = new Shell();
                shell.addTab("One", Icons.CHECK, page);
                phone(platform, shell, true);
                var dock = ModalSheet.of(sheet);
                var area = content.getParent();

                var fab = new FloatingActionButton(Icons.REFRESH, () -> {
                });
                page.setFab(fab);
                assertSame(dock, ModalSheet.of(sheet), platform + " the same dock");
                assertSame(area.getParent(), dock.getParent(), platform.name());
                assertTrue(isIn(fab, area), platform.name());
                var view = area.getParent().getChildrenUnmodifiable();
                assertTrue(view.indexOf(area) < view.indexOf(dock), platform + " under the sheet");
                assertNull(fab.getSkin(), platform + " styled in the pulse");

                page.setFab(null);
                assertSame(dock, ModalSheet.of(sheet), platform.name());
                assertFalse(isIn(fab, shell), platform.name());
            });
        }
    }

    // content that is set while the page shows goes into the same view, under the FAB of the page
    @FxTest
    public void swapsTheContent() {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxTestToolkit.runAndWait(() -> {
                var old = new StackPane();
                var page = new Page("Map", old);
                var fab = new FloatingActionButton(Icons.ADD, () -> {
                });
                page.setFab(fab);
                var shell = new Shell();
                shell.addTab("One", Icons.CHECK, page);
                phone(platform, shell, true);
                var view = page.getTopAppBar().getParent();

                var content = new StackPane();
                page.setContent(content);
                layOut(shell);
                assertSame(view, page.getTopAppBar().getParent(), platform + " the same view");
                assertTrue(isIn(content, view), platform + " the new content shows");
                assertFalse(isIn(old, view), platform + " the old content out");
                assertSame(content.getParent(), fab.getParent(), platform + " the FAB over it");
                assertEquals(393, content.getWidth(), platform + " laid out");
            });
        }
    }

    private static void phone(MobileOs platform, Shell shell, boolean reducedMotion) {
        var scene = new Scene(new MobileRoot(shell), 393, 852);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(reducedMotion);
        shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
        for (int i = 0; i < 2; i++) {
            layOut(shell);
        }
    }

    private static void layOut(Shell shell) {
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    private static boolean isIn(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

}
