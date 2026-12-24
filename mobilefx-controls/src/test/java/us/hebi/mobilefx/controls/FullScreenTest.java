package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Full-screen content over the root. It slides up on iOS, comes up with a fade on Android, and leaves its layer after
 * the exit. It hides what it covers once it is at rest, and the sheets of its shell show above it. Back goes to it
 * before the shell below. When it closes, it gives back the focus and the orientation lock of the phone. A shell in it
 * gets the safe area of the system and is lifted by the keyboard.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public class FullScreenTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void slidesUpOnIosAndFadesUpOnAndroid() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.FULL, MobileTheme.Animations.CROSS_FADE}) {
                FxTestToolkit.runAndWait(() -> {
                    String what = platform + " " + level;
                    var content = shell("Content");
                    var root = root(platform, content);
                    MotionScenes.setAnimations(root.getScene(), level);
                    var app = shell("App");
                    root.showFullScreen(app);
                    var cover = cover(root, 0);
                    assertSame(cover, app.getParent());
                    assertTrue(root.isFullScreenShowing(), what);
                    assertTrue(root.isOverlayShowing(), what);
                    boolean fades = level == MobileTheme.Animations.CROSS_FADE;
                    if (platform.isIos() && !fades) {
                        assertEquals(HEIGHT, cover.getTranslateY(), what + " from below the screen");
                        assertEquals(1, cover.getOpacity(), what);
                    } else {
                        assertEquals(fades ? 0 : HEIGHT * 0.1, cover.getTranslateY(), 0.5, what + " a little lower");
                        assertEquals(0, cover.getOpacity(), what + " faded out");
                    }

                    FxTestToolkit.advance(Duration.millis(100));
                    assertTrue(content.isVisible(), what + " the content shows while it comes up");
                    if (platform.isIos() && !fades) {
                        assertTrue(cover.getTranslateY() < HEIGHT, what + " on its way up");
                    } else {
                        assertTrue(cover.getOpacity() > 0, what + " fading in");
                    }
                    FxTestToolkit.advance(Duration.seconds(1));
                    assertEquals(0, cover.getTranslateY(), 0.01, what);
                    assertEquals(1, cover.getOpacity(), 0.01, what);
                    assertFalse(content.isVisible(), what + " covered, so not drawn");

                    root.hideFullScreen(app);
                    assertFalse(root.isFullScreenShowing(), what);
                    assertTrue(content.isVisible(), what + " again from the start of the hide");
                    assertTrue(cover.isMouseTransparent(), what);
                    assertSame(root.getLayer(Layer.FULL_SCREEN), cover.getParent(), what + " while it leaves");
                    assertTrue(root.isOverlayShowing(), what + " while it leaves");
                    FxTestToolkit.advance(Duration.millis(50));
                    if (platform.isIos() && !fades) {
                        assertTrue(cover.getTranslateY() > 0, what + " goes down");
                    } else {
                        assertTrue(cover.getOpacity() < 1, what + " fades out");
                    }
                    FxTestToolkit.advance(Duration.seconds(1));
                    assertNull(cover.getParent(), what + " gone after its exit");
                    assertFalse(root.isOverlayShowing(), what);
                    assertTrue(content.isVisible(), what);
                });
            }
        }
    }

    @FxTest
    public void withoutMotionAtOnce() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(MobileOs.IOS, content);
            var app = new StackPane();
            root.showFullScreen(app);
            assertEquals(0, cover(root, 0).getTranslateY());
            assertFalse(content.isVisible());
            root.hideFullScreen(app);
            assertTrue(root.getLayer(Layer.FULL_SCREEN).getNodes().isEmpty());
            assertTrue(content.isVisible());
        });
    }

    // sheets, dialogs, and menus of the app in the cover show above it, and the sheet of the covered shell closes as on
    // a navigation
    @FxTest
    public void overlaysAboveIt() {
        FxTestToolkit.runAndWait(() -> {
            var content = shell("Content");
            var root = root(MobileOs.ANDROID, content);
            content.showSheet(new BottomSheet("Content's"));
            var dialog = new SceneDialog("Stays?", null, ButtonType.OK);
            dialog.show(content, result -> {
            });
            var app = shell("App");
            root.showFullScreen(app);
            assertFalse(content.isSheetShowing(), "the content's sheet closed");
            assertEquals(1, root.getLayer(Layer.DIALOG).getNodes().size(), "a dialog stays");
            dialog.hide();

            app.showSheet(new BottomSheet("App's"));
            assertTrue(app.isSheetShowing());
            var children = root.getChildrenUnmodifiable();
            assertTrue(children.indexOf(root.getLayer(Layer.SHEET)) > children.indexOf(root.getLayer(Layer.FULL_SCREEN)));
            assertEquals(1, root.getLayer(Layer.SHEET).getNodes().size());

            // a screen reader gets the sheet over the cover, then the cover, never the content
            var shown = (List<?>) root.queryAccessibleAttribute(AccessibleAttribute.CHILDREN);
            assertSame(root.getLayer(Layer.SHEET).getNodes().getFirst(), shown.getFirst());
            assertTrue(root.back());
            shown = (List<?>) root.queryAccessibleAttribute(AccessibleAttribute.CHILDREN);
            assertSame(cover(root, 0), shown.getFirst());
            assertFalse(shown.contains(content));
        });
    }

    // Back, Escape, and a back button in the cover have the same order. First the overlays close, then the shell in the
    // cover pops and goes to its first tab, then the cover hides, and only then the covered shell goes back.
    @FxTest
    public void backInTheCoverFirst() {
        for (String by : new String[]{"root", "content shell", "escape"}) {
            FxTestToolkit.runAndWait(() -> {
                var content = shell("Content");
                var root = root(MobileOs.ANDROID, content);
                content.push(page("Content detail"));
                var app = new Shell();
                app.addTab("One", Icons.CHECK, page("App"));
                var two = app.addTab("Two", Icons.CHECK, page("Second"));
                root.showFullScreen(app);
                app.select(two);
                app.push(page("Detail"));
                app.showSheet(new BottomSheet("Sheet"));

                back(root, content, by);
                assertFalse(app.isSheetShowing(), by + " the sheet first");
                assertEquals("Detail", title(app), by);
                back(root, content, by);
                assertEquals("Second", title(app), by + " pops in the cover");
                back(root, content, by);
                assertEquals("App", title(app), by + " the cover's first tab");
                assertTrue(root.isFullScreenShowing(), by);
                assertEquals("Content detail", title(content), by + " the content's shell untouched");
                back(root, content, by);
                assertFalse(root.isFullScreenShowing(), by + " then the cover hides");
                assertEquals("Content detail", title(content), by);
                back(root, content, by);
                assertEquals("Content", title(content), by + " then the content's shell");
            });
        }
        FxTestToolkit.runAndWait(() -> {
            var root = root(MobileOs.IOS, shell("Content"));
            var app = shell("App");
            root.showFullScreen(app);
            app.push(page("Detail"));
            // what the back button of the pushed page calls
            assertTrue(app.back());
            assertEquals("App", title(app), "the cover's back button");
            assertTrue(root.isFullScreenShowing());

            var plain = new StackPane();
            root.showFullScreen(plain);
            assertTrue(root.back());
            assertNull(plain.getParent().getParent(), "one without a shell hides");
            assertSame(app.getParent(), cover(root, 0));
        });
    }

    @FxTest
    public void coversStack() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(MobileOs.IOS, content);
            root.getScene().getPreferences().setReducedMotion(false);
            var first = shell("First");
            var second = shell("Second");
            root.showFullScreen(first);
            FxTestToolkit.advance(Duration.seconds(1));
            root.showFullScreen(second);
            assertSame(second.getParent(), cover(root, 1), "the last shown on top");
            assertTrue(first.getParent().isVisible(), "while the second comes up");
            FxTestToolkit.advance(Duration.seconds(1));
            assertFalse(content.isVisible());
            assertFalse(first.getParent().isVisible(), "covered by the second");
            assertTrue(second.getParent().isVisible());

            assertTrue(root.back());
            assertTrue(first.getParent().isVisible(), "the second hides");
            assertFalse(content.isVisible(), "still under the first");
            FxTestToolkit.advance(Duration.seconds(1));
            assertNull(second.getParent().getParent());
            root.hideFullScreen(first);
            assertTrue(content.isVisible());
            FxTestToolkit.advance(Duration.seconds(1));
            assertTrue(root.getLayer(Layer.FULL_SCREEN).getNodes().isEmpty());
        });
    }

    // a landscape cover that closes over a portrait page leaves the phone free to turn again and the screen to dim
    @FxTest
    public void pageBelowTakesOverAsItHides() {
        FxTestToolkit.runAndWait(() -> {
            try (var host = FakeHost.install()) {
                var locks = host.getOrientationLocks();
                var screenOn = host.getKeepScreenOnStates();
                var content = shell("Content");
                var root = root(MobileOs.IOS, content);
                var first = shell("First");
                first.getCurrentPage().setKeepScreenOn(true);
                var second = shell("Second");
                second.getCurrentPage().setOrientationLock(OrientationLock.LANDSCAPE);
                root.showFullScreen(first);
                root.showFullScreen(second);

                locks.clear();
                screenOn.clear();
                root.hideFullScreen(second);
                assertEquals(List.of(OrientationLock.ANY), locks, "the first cover's page below");
                assertEquals(List.of(true), screenOn);

                locks.clear();
                screenOn.clear();
                root.hideFullScreen(first);
                assertEquals(List.of(false), screenOn, "the content's page");
            }
        });
    }

    // e.g. a timer on a covered page that turns keepScreenOn off while the page in the cover asks for it
    @FxTest
    public void coveredShellKeepsItsPageToItself() {
        FxTestToolkit.runAndWait(() -> {
            try (var host = FakeHost.install()) {
                var locks = host.getOrientationLocks();
                var screenOn = host.getKeepScreenOnStates();
                var content = shell("Content");
                var root = root(MobileOs.IOS, content);
                var app = shell("App");
                app.getCurrentPage().setKeepScreenOn(true);
                root.showFullScreen(app);

                locks.clear();
                screenOn.clear();
                content.getCurrentPage().setKeepScreenOn(true);
                content.getCurrentPage().setKeepScreenOn(false);
                content.getCurrentPage().setOrientationLock(OrientationLock.LANDSCAPE);
                assertEquals(List.of(), screenOn, "the cover's page keeps the screen on");
                assertEquals(List.of(), locks);

                root.hideFullScreen(app);
                assertEquals(List.of(OrientationLock.LANDSCAPE), locks, "the content's page once it shows");
                assertEquals(List.of(false), screenOn);
            }
        });
    }

    @FxTest
    public void pageLocksToLandscapeLeft() {
        FxTestToolkit.runAndWait(() -> {
            try (var host = FakeHost.install()) {
                var locks = host.getOrientationLocks();
                var content = shell("Content");
                root(MobileOs.IOS, content);

                locks.clear();
                content.getCurrentPage().setOrientationLock(OrientationLock.LANDSCAPE_LEFT);
                assertEquals(List.of(OrientationLock.LANDSCAPE_LEFT), locks);
                assertEquals(OrientationLock.LANDSCAPE_LEFT, MobileTheme.getAppliedOrientationLock());
                content.getCurrentPage().setOrientationLock(null);
            }
        });
    }

    // e.g. while a recording runs, over pages that keep the default
    @FxTest
    public void shellKeepsScreenOn() {
        FxTestToolkit.runAndWait(() -> {
            try (var host = FakeHost.install()) {
                var screenOn = host.getKeepScreenOnStates();
                var content = shell("Content");
                root(MobileOs.IOS, content);

                screenOn.clear();
                content.setKeepScreenOn(true);
                assertEquals(List.of(true), screenOn, "the shell's while its page asks for none");
                assertTrue(MobileTheme.isKeepingScreenOn());
                content.getCurrentPage().setKeepScreenOn(true);
                content.setKeepScreenOn(false);
                assertEquals(List.of(true), screenOn, "the page's own");
                content.getCurrentPage().setKeepScreenOn(false);
                assertEquals(List.of(true, false), screenOn);
                assertFalse(MobileTheme.isKeepingScreenOn());
            }
        });
    }

    @FxTest
    public void focusComesBack() {
        FxTestToolkit.runAndWait(() -> {
            var button = new Button("Open");
            var root = root(MobileOs.IOS, new StackPane(button));
            button.requestFocus();
            var field = new TextField();
            var app = new VBox(field);
            root.showFullScreen(app);
            assertSame(cover(root, 0), root.getScene().getFocusOwner(), "a field below would keep its keyboard");
            field.requestFocus();
            root.hideFullScreen(app);
            assertSame(button, root.getScene().getFocusOwner());
        });
    }

    // under the root of the window, same as the shell in the content
    @FxTest
    public void shellInTheCoverGetsTheSystemSafeArea() {
        var system = new Insets(59, 0, 34, 0);
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                try (var host = FakeHost.install()) {
                    host.setSafeArea(system);
                    var content = shell("Content");
                    var root = root(platform, content);
                    var app = shell("App");
                    root.showFullScreen(app);
                    layOut(root);
                    assertEquals(system, Shell.findSafeArea(app.getCurrentPage().getTopAppBar()), platform.name());
                    assertEquals(content.getCurrentPage().getTopAppBar().getPadding(), app.getCurrentPage().getTopAppBar().getPadding(),
                            platform + " the content shell's");
                    assertEquals(system.getTop(), app.getCurrentPage().getTopAppBar().getPadding().getTop(), platform.name());
                }
            });
        }
    }

    @FxTest
    public void keyboardLiftsAFieldInTheCover() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var root = root(platform, shell("Content"));
                var fields = new VBox(8);
                for (int i = 0; i < 20; i++) {
                    fields.getChildren().add(new TextField("Field " + i));
                }
                var scroll = new ScrollPane(fields);
                scroll.setFitToWidth(true);
                var app = new Shell();
                app.addTab("Form", Icons.CHECK, new Page("Form", scroll));
                root.showFullScreen(app);
                layOut(root);
                var field = fields.getChildren().stream()
                        .filter(node -> Nodes.getSceneBounds(node).getMaxY() > HEIGHT - KEYBOARD && Nodes.getSceneBounds(node).getMaxY() < HEIGHT)
                        .findFirst().orElseThrow();
                field.requestFocus();
                root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(root.getScene());
                assertTrue(Nodes.getSceneBounds(field).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard at " + Nodes.getSceneBounds(field));
                assertTrue(app.lookup(".pages") instanceof Region pages && pages.getPadding().getBottom() > 0, platform + " the pages end above it");

                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(root.getScene());
                assertEquals(0, ((Region) app.lookup(".pages")).getPadding().getBottom(), platform + " restored");
            });
        }
    }

    // A shell that slides up over an open keyboard gets the same page padding as a shell that shows at once. Its way up
    // from below the screen must not add to the padding. On a phone with Android 16 a keyboard of 2 dp from the grown
    // surface squeezed the pages of the demos under their bars with the iOS theme, and they stayed blank until a
    // platform switch laid them out again.
    @FxTest
    public void aCoverComingUpPadsByTheKeyboardOnly() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                double atOnce = paddingOverKeyboard(platform, false);
                assertTrue(atOnce > 0, platform.name());
                assertEquals(atOnce, paddingOverKeyboard(platform, true), 0.01, platform.name());
            });
        }
    }

    // the bottom padding of the pages in a shell that was shown full screen over an open keyboard, once it is at rest
    private static double paddingOverKeyboard(MobileOs platform, boolean motion) {
        var root = root(platform, shell("Content"));
        if (motion) {
            MotionScenes.setAnimations(root.getScene(), MobileTheme.Animations.FULL);
        }
        root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
        var app = shell("App");
        root.showFullScreen(app);
        layOut(root);
        FxTestToolkit.advance(Duration.seconds(1));
        assertEquals(0, cover(root, 0).getTranslateY(), 0.01, platform + " at rest");
        return ((Region) app.lookup(".pages")).getPadding().getBottom();
    }

    private static void back(MobileRoot root, Shell content, String by) {
        switch (by) {
            case "root" -> assertTrue(root.back() || content.back());
            case "content shell" -> assertTrue(content.back());
            default -> {
                var scene = root.getScene();
                var target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene;
                Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            }
        }
    }

    private static String title(Shell shell) {
        return shell.getCurrentPage().getTopAppBar().getTitle();
    }

    private static Node cover(MobileRoot root, int index) {
        return root.getLayer(Layer.FULL_SCREEN).getNodes().get(index);
    }

    // two tabs, where the name is the title of the root page in the first tab
    private static Shell shell(String name) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page(name));
        shell.addTab("Two", Icons.CHECK, page("Second"));
        return shell;
    }

    private static Page page(String title) {
        var content = new StackPane();
        return new Page(title, content);
    }

    // under reduced motion, so a cover is there and gone at once
    private static MobileRoot root(MobileOs platform, Node content) {
        var root = new MobileRoot(content);
        var scene = new Scene(root, WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        layOut(root);
        return root;
    }

    private static void layOut(MobileRoot root) {
        root.applyCss();
        root.resize(WIDTH, HEIGHT);
        root.layout();
        root.applyCss();
        root.layout();
    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 700;
    private static final double KEYBOARD = 300;

}
