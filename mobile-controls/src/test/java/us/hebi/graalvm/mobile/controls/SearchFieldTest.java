package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The field at the theme's height with the editor in the caret skin, the clear button only with
 * text, and Cancel closed without the focus
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SearchFieldTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void partsAndSizesFromTheThemes() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var control = new SearchField();
                layOut(platform, control);
                assertInstanceOf(SearchFieldSkin.class, control.getSkin(), platform.name());
                assertEquals(platform == MobileOs.IOS ? 36 : 56, field(control).getHeight(), platform.name());
                assertEquals(CaretTextFieldSkin.class, control.getEditor().getSkin().getClass(), platform.name());
                assertNotNull(control.lookup(".search-icon"), platform.name());
                assertEquals(0, cancel(control).getWidth(), platform.name() + " without the focus");
                assertEquals(control.getWidth(), field(control).getWidth(), platform.name());
                assertEquals(field(control).getHeight(), control.getHeight(), platform.name());
            });
        }
    }

    @Test
    public void clearOnlyWithText() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new SearchField();
            layOut(MobileOs.IOS, control);
            var clear = control.lookup(".clear");
            assertFalse(clear.isVisible());
            control.setText("arm");
            assertTrue(clear.isVisible());
            cancel(control).fire();
            assertEquals("", control.getText());
            assertFalse(clear.isVisible());
        });
    }

    @Test
    public void cancelOpensWithTheFocusOnIos() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var control = FxPlatform.runAndWait(SearchField::new);
            FxPlatform.showScene(() -> {
                var scene = new Scene(new StackPane(control));
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 200);
            FxPlatform.runAndWait(() -> control.getEditor().requestFocus());
            if (platform == MobileOs.IOS) {
                // open and laid out with the field beside it
                FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> cancel(control).getWidth() > 40
                        && Math.abs(control.getWidth() - cancel(control).getWidth() - field(control).getWidth()) <= 1));
            } else {
                FxPlatform.waitForEvents();
                assertEquals(0, FxPlatform.runAndWait(() -> cancel(control).getWidth()));
            }
        }
    }

    @Test
    public void cancelDropsTheFocusUnderARootThatRefusesIt() throws Exception {
        var control = FxPlatform.runAndWait(SearchField::new);
        var scene = FxPlatform.showScene(() -> {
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
        FxPlatform.runAndWait(() -> control.getEditor().requestFocus());
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> cancel(control).getWidth() > 40));
        FxPlatform.runAndWait(() -> cancel(control).fire());
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> cancel(control).getWidth() == 0));
        FxPlatform.runAndWait(() -> {
            assertNotSame(control.getEditor(), scene.getFocusOwner());
            assertFalse(control.getEditor().isFocused());
        });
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

    private static Region field(SearchField control) {
        return (Region) control.lookup(".field");
    }

    private static Button cancel(SearchField control) {
        return (Button) control.lookup(".cancel");
    }

}
