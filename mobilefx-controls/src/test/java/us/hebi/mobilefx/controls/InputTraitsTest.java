package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The input traits that a node stores for the host, and the focus when the keyboard hides
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public class InputTraitsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void keptOnTheNode() {
        FxTestToolkit.runAndWait(() -> {
            var field = new TextField();
            assertNull(InputTraits.getKeyboardType(field));
            assertNull(InputTraits.getKeyboardDoneBar(field));
            InputTraits.setKeyboardType(field, InputTraits.KeyboardType.EMAIL);
            InputTraits.setKeyboardDoneBar(field, true);
            assertEquals(InputTraits.KeyboardType.EMAIL, InputTraits.getKeyboardType(field));
            assertEquals(true, InputTraits.getKeyboardDoneBar(field));
            assertNull(InputTraits.getKeyboardType(new TextField()), "per node");
            InputTraits.setKeyboardType(field, null);
            InputTraits.setKeyboardDoneBar(field, null);
            assertNull(InputTraits.getKeyboardType(field));
            assertNull(InputTraits.getKeyboardDoneBar(field));
            assertTrue(field.getProperties().isEmpty(), "nothing left behind");
        });
    }

    @FxTest
    public void blursOnKeyboardHideOnIos() {
        var field = new TextField();
        var other = new TextField();
        FxTestToolkit.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(field, other), (root, host) -> {
            showAndHide(root, host, field, true);
            assertSame(root, root.getScene().getFocusOwner(), "Done takes the focus off the field");

            showAndHide(root, host, field, false);
            assertSame(root, root.getScene().getFocusOwner(), "a swipe that keeps the field asked as well");

            host.setKeyboardOwner(field);
            root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
            other.requestFocus();
            host.setKeyboardOwner(null);
            root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
            assertSame(other, root.getScene().getFocusOwner(), "the field the focus moved to keeps it");
        }));
    }

    @FxTest
    public void keepsFocusOnKeyboardHideOnAndroid() {
        var field = new TextField();
        FxTestToolkit.runAndWait(() -> withKeyboard(MobileOs.ANDROID, new VBox(field), (root, host) -> {
            showAndHide(root, host, field, false);
            assertSame(field, root.getScene().getFocusOwner(), "back leaves the focus");

            InputTraits.setClearFocusOnKeyboardHide(field, true);
            showAndHide(root, host, field, false);
            assertSame(root, root.getScene().getFocusOwner(), "unless the field says so");
        }));
    }

    @FxTest
    public void hideKeyboardAsksTheHostToHideIt() {
        var field = new TextField();
        FxTestToolkit.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(field), (root, host) -> {
            field.requestFocus();
            host.setKeyboardOwner(field);
            InputTraits.hideKeyboard(field);
            assertEquals(List.of(field), host.getHideKeyboardRequests());
        }));
    }

    @FxTest
    public void hideKeyboardFromANodeAroundTheField() {
        var field = new TextField();
        var box = new VBox(field);
        var other = new VBox();
        FxTestToolkit.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(box, other), (root, host) -> {
            field.requestFocus();
            host.setKeyboardOwner(field);
            InputTraits.hideKeyboard(other);
            assertEquals(List.of(), host.getHideKeyboardRequests(), "not for a node beside the field");
            InputTraits.hideKeyboard(box);
            assertEquals(List.of(field), host.getHideKeyboardRequests(), "the host gets the field");
        }));
    }

    @FxTest
    public void clearFocusMovesItToTheRoot() {
        var field = new TextField();
        var box = new VBox(field);
        var other = new VBox();
        FxTestToolkit.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(box, other), (root, host) -> {
            field.requestFocus();
            InputTraits.clearFocus(other);
            assertSame(field, root.getScene().getFocusOwner(), "not for a node beside the field");
            InputTraits.clearFocus(box);
            assertSame(root, root.getScene().getFocusOwner(), "the root takes it from a node around the field");
        }));
    }

    private static void showAndHide(MobileRoot root, FakeHost host, TextField field, boolean done) {
        field.requestFocus();
        host.setKeyboardOwner(field);
        root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
        assertSame(field, root.getScene().getFocusOwner());
        if (done) {
            host.setKeyboardOwner(null);
        }
        root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
    }

    private static void withKeyboard(MobileOs platform, Node content, BiConsumer<MobileRoot, FakeHost> test) {
        var before = MobileTheme.getPlatform();
        MobileTheme.setPlatform(platform);
        try (var host = FakeHost.install()) {
            host.setKeyboardOwner(null);
            var root = new MobileRoot(content);
            new Scene(root, 400, 800);
            test.accept(root, host);
        } finally {
            MobileTheme.setPlatform(before);
        }
    }

    private static final double KEYBOARD = 300;

}
