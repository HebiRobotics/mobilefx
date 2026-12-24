package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The field has the height of the theme and an editor with the caret skin. The clear button only shows with text, and
 * the cancel button stays closed until a tap starts the search.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SearchBarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void partsAndSizesFromTheThemes() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SearchBar();
                layOut(platform, control);
                assertInstanceOf(SearchBarSkin.class, control.getSkin(), platform.name());
                assertEquals(platform.isIos() ? 44 : 56, field(control).getHeight(), platform.name());
                assertEquals(CaretTextFieldSkin.class, control.getEditor().getSkin().getClass(), platform.name());
                assertNotNull(control.lookup(".search-icon"), platform.name());
                assertEquals(0, cancel(control).getWidth(), platform.name() + " before a tap");
                assertEquals(control.getWidth(), field(control).getWidth(), platform.name());
                assertEquals(field(control).getHeight(), control.getHeight(), platform.name());
                // the medium weight of UISearchBarTextField is the bold style of the JavaFX System font (medium in
                // _type)
                assertEquals(platform.isIos(), control.getEditor().getFont().getStyle().toLowerCase().contains("bold"), platform.name());
                // the clear button of UISearchTextField is an x in a filled 17 pt circle, and in Compose it is an icon
                var clear = (Region) control.lookup(".clear");
                boolean filled = clear.getBackground() != null && clear.getBackground().getFills().stream()
                        .anyMatch(fill -> fill.getFill() instanceof Color color && color.getOpacity() > 0);
                assertEquals(platform.isIos(), filled, platform.name());
                if (filled) {
                    assertEquals(28 - 2 * 5.5, 28 - 2 * clear.getBackground().getFills().getFirst().getInsets().getTop(), 0.01);
                }
            });
        }
    }

    @FxTest
    public void clearTargetFromTheThemes() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SearchBar();
                control.setText("arm");
                layOut(platform, control);
                // Compose's IconButton is a 48 dp target around a 24 dp icon, UIKit's x sits in the 17 pt circle
                var clear = (Region) control.lookup(".clear");
                var icon = (Region) clear.lookup(".icon");
                double target = platform.isIos() ? 28 : 48;
                double glyph = platform.isIos() ? 24 * 0.67 : 24;
                assertEquals(target, clear.getWidth(), platform.name());
                assertEquals(target, clear.getHeight(), platform.name());
                assertEquals(glyph, icon.getWidth() * icon.getScaleX(), 0.01, platform.name());
                assertTrue(clear.getBoundsInParent().getMaxX() <= field(control).getWidth(), platform.name());
                assertEquals(platform.isIos() ? 44 : 56, field(control).getHeight(), platform.name());
                // Without trailing nodes of the app, only the end padding of the field follows. The glyph in Compose is
                // 16 from the end.
                double fromEnd = field(control).getWidth() - clear.getBoundsInParent().getMaxX();
                assertEquals(platform.isIos() ? 8 : 4, fromEnd, 0.5, platform.name());
            });
        }
    }

    @FxTest
    public void clearOnlyWithText() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SearchBar();
            layOut(MobileOs.IOS, control);
            var clear = control.lookup(".clear");
            assertFalse(clear.isVisible());
            control.setText("arm");
            assertTrue(clear.isVisible());
            fire(cancel(control));
            assertEquals("", control.getText());
            assertFalse(clear.isVisible());
        });
    }

    @FxTest
    public void cancelOpensWithATapOnIos() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var control = FxTestToolkit.runAndWait(SearchBar::new);
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(new StackPane(control));
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 200);
            FxTestToolkit.runAndWait(() -> SearchViewTest.tap(control.getEditor()));
            if (platform.isIos()) {
                // open and laid out with the field beside it
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> cancel(control).getWidth() >= 11 + 44 - 0.5
                        && Math.abs(control.getWidth() - cancel(control).getWidth() - field(control).getWidth()) <= 1));
                // the 44 pt round button 11 pt beside the field, measured on the iPhone 14 Pro, iOS 27
                FxTestToolkit.runAndWait(() -> {
                    assertEquals(11 + 44, cancel(control).getWidth(), 0.5);
                    assertEquals(44, cancel(control).getHeight());
                    assertTrue(cancel(control).isVisible());
                });
            } else {
                FxTestToolkit.waitForEvents();
                assertEquals(0, FxTestToolkit.runAndWait(() -> cancel(control).getWidth()));
                // closed, no target of zero width for a finger or a screen reader
                assertFalse(FxTestToolkit.runAndWait(() -> cancel(control).isVisible()));
            }
        }
    }

    @FxTest
    public void cancelDropsTheFocusUnderARootThatRefusesIt() throws Exception {
        var control = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = FxTestToolkit.showScene(() -> {
            // ignores a focus request, as one that forwards it would
            var root = new StackPane(new VBox(control)) {
                @Override
                public void requestFocus() {
                }
            };
            var result = new Scene(root);
            result.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return result;
        }, 393, 200);
        FxTestToolkit.runAndWait(() -> SearchViewTest.tap(control.getEditor()));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> cancel(control).getWidth() > 40));
        FxTestToolkit.runAndWait(() -> fire(cancel(control)));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> cancel(control).getWidth() == 0));
        FxTestToolkit.runAndWait(() -> {
            assertNotSame(control.getEditor(), scene.getFocusOwner());
            assertFalse(control.getEditor().isFocused());
        });
    }

    @FxTest
    public void aDisabledFieldDoesNotHandTheFocusToTheEditor() throws Exception {
        var control = FxTestToolkit.runAndWait(SearchBar::new);
        var other = FxTestToolkit.runAndWait(() -> new TextField());
        var scene = FxTestToolkit.showScene(() -> {
            var result = new Scene(new VBox(other, control));
            result.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return result;
        }, 393, 200);
        FxTestToolkit.runAndWait(() -> other.requestFocus());
        FxTestToolkit.waitForEvents();
        assertSame(other, FxTestToolkit.runAndWait(scene::getFocusOwner));
        FxTestToolkit.runAndWait(() -> other.setDisable(true));
        FxTestToolkit.waitForEvents();
        assertNotSame(control.getEditor(), FxTestToolkit.runAndWait(scene::getFocusOwner));
    }

    @FxTest
    public void leadingInPlaceOfTheSearchIcon() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SearchBar();
                var back = new IconButton(Icons.ARROW_BACK, () -> {
                });
                control.setLeading(back);
                layOut(platform, control);
                assertNull(control.lookup(".search-icon"), platform.name());
                assertSame(control.lookup(".leading"), back.getParent(), platform.name());
                assertTrue(back.isVisible(), platform.name());
                // the button only runs its action, like the back arrow, and does not start the search
                SearchViewTest.tap(back);
                assertFalse(control.isExpanded(), platform.name());
                control.setLeading(null);
                assertNotNull(control.lookup(".search-icon"), platform.name());
                assertNull(back.getParent(), platform.name());
            });
        }
    }

    @FxTest
    public void backArrowInPlaceOfTheLeadingWhileExpandedOnAndroid() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SearchBar();
                var logo = new Region();
                control.setLeading(logo);
                layOut(platform, control);
                control.setExpanded(true);
                control.getScene().getRoot().applyCss();
                assertEquals(platform.isIos(), logo.isVisible(), platform.name());
                assertEquals(platform.isAndroid(), control.lookup(".back").isVisible(), platform.name());
            });
        }
    }

    @FxTest
    public void floatingFieldCachedWithItsShadow() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var plain = new SearchBar();
                var floating = new SearchBar();
                floating.getStyleClass().add("floating");
                layOut(platform, new VBox(plain, floating));
                assertNotNull(field(floating).getEffect(), platform.name());
                assertTrue(field(floating).isCache(), platform.name());
                assertNull(field(plain).getEffect(), platform.name());
                assertFalse(field(plain).isCache(), platform.name());
            });
        }
    }

    private static void layOut(MobileOs platform, Node node) {
        var root = new StackPane(node);
        var scene = new Scene(root, 393, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        // the first pass creates the skin
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    private static Region field(SearchBar control) {
        return (Region) control.lookup(".field");
    }

    private static IconButton cancel(SearchBar control) {
        return (IconButton) control.lookup(".cancel");
    }

    private static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

}
