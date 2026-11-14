package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The keys and the Done bar a node keeps for the host, null for the defaults
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public class InputTraitsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void keptOnTheNode() {
        FxTester.runAndWait(() -> {
            var field = new TextField();
            assertNull(InputTraits.getKeyboard(field));
            assertNull(InputTraits.getKeyboardAccessory(field));
            InputTraits.setKeyboard(field, InputTraits.Keys.EMAIL);
            InputTraits.setKeyboardAccessory(field, true);
            assertEquals(InputTraits.Keys.EMAIL, InputTraits.getKeyboard(field));
            assertEquals(true, InputTraits.getKeyboardAccessory(field));
            assertNull(InputTraits.getKeyboard(new TextField()), "per node");
            InputTraits.setKeyboard(field, null);
            InputTraits.setKeyboardAccessory(field, null);
            assertNull(InputTraits.getKeyboard(field));
            assertNull(InputTraits.getKeyboardAccessory(field));
            assertTrue(field.getProperties().isEmpty(), "nothing left behind");
        });
    }

    @FxTest
    public void blursOnKeyboardHideOnIos() {
        var field = new TextField();
        var other = new TextField();
        FxTester.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(field, other), (root, host) -> {
            showAndHide(root, host, field, true);
            assertSame(root, root.getScene().getFocusOwner(), "Done takes the focus off the field");

            showAndHide(root, host, field, false);
            assertSame(root, root.getScene().getFocusOwner(), "a swipe that keeps the field asked as well");

            host.setKeyboardOwner(field);
            root.applyKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
            other.requestFocus();
            host.setKeyboardOwner(null);
            root.applyKeyboard(0, Duration.ZERO, Motion.STANDARD);
            assertSame(other, root.getScene().getFocusOwner(), "the field the focus moved to keeps it");
        }));
    }

    @FxTest
    public void keepsFocusOnKeyboardHideOnAndroid() {
        var field = new TextField();
        FxTester.runAndWait(() -> withKeyboard(MobileOs.ANDROID, new VBox(field), (root, host) -> {
            showAndHide(root, host, field, false);
            assertSame(field, root.getScene().getFocusOwner(), "back leaves the focus");

            InputTraits.setBlurOnKeyboardHide(field, true);
            showAndHide(root, host, field, false);
            assertSame(root, root.getScene().getFocusOwner(), "unless the field says so");
        }));
    }

    @FxTest
    public void hideKeyboardPutsItAway() {
        var field = new TextField();
        FxTester.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(field), (root, host) -> {
            field.requestFocus();
            host.setKeyboardOwner(field);
            InputTraits.hideKeyboard(field);
            assertEquals(List.of(field), host.getHiddenKeyboards());
        }));
    }

    @FxTest
    public void hideKeyboardFromANodeAroundTheField() {
        var field = new TextField();
        var box = new VBox(field);
        var other = new VBox();
        FxTester.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(box, other), (root, host) -> {
            field.requestFocus();
            host.setKeyboardOwner(field);
            InputTraits.hideKeyboard(other);
            assertEquals(List.of(), host.getHiddenKeyboards(), "not for a node beside the field");
            InputTraits.hideKeyboard(box);
            assertEquals(List.of(field), host.getHiddenKeyboards(), "the host gets the field");
        }));
    }

    @FxTest
    public void clearFocusMovesItToTheRoot() {
        var field = new TextField();
        var box = new VBox(field);
        var other = new VBox();
        FxTester.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(box, other), (root, host) -> {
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
        root.applyKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
        assertSame(field, root.getScene().getFocusOwner());
        if (done) {
            host.setKeyboardOwner(null);
        }
        root.applyKeyboard(0, Duration.ZERO, Motion.STANDARD);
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
