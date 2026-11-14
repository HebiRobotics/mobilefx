package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;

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
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void keptOnTheNode() {
        FxPlatform.runAndWait(() -> {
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

    @TestFx
    public void blursOnKeyboardHideOnIos() {
        var field = new TextField();
        var other = new TextField();
        FxPlatform.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(field, other), (root, owner) -> {
            showAndHide(root, owner, field, true);
            assertSame(root, root.getScene().getFocusOwner(), "Done takes the focus off the field");

            showAndHide(root, owner, field, false);
            assertSame(root, root.getScene().getFocusOwner(), "a swipe that keeps the field asked as well");

            owner.set(field);
            root.applyKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
            other.requestFocus();
            owner.set(null);
            root.applyKeyboard(0, Duration.ZERO, Motion.STANDARD);
            assertSame(other, root.getScene().getFocusOwner(), "the field the focus moved to keeps it");
        }));
    }

    @TestFx
    public void keepsFocusOnKeyboardHideOnAndroid() {
        var field = new TextField();
        FxPlatform.runAndWait(() -> withKeyboard(MobileOs.ANDROID, new VBox(field), (root, owner) -> {
            showAndHide(root, owner, field, false);
            assertSame(field, root.getScene().getFocusOwner(), "back leaves the focus");

            InputTraits.setBlurOnKeyboardHide(field, true);
            showAndHide(root, owner, field, false);
            assertSame(root, root.getScene().getFocusOwner(), "unless the field says so");
        }));
    }

    @TestFx
    public void hideKeyboardPutsItAway() {
        var field = new TextField();
        var hidden = new SimpleObjectProperty<Node>();
        FxPlatform.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(field), (root, owner) -> {
            MobileTheme.Host.setSystemHideKeyboard(hidden::set);
            try {
                field.requestFocus();
                owner.set(field);
                InputTraits.hideKeyboard(field);
                assertSame(field, hidden.get());
            } finally {
                MobileTheme.Host.setSystemHideKeyboard(null);
            }
        }));
    }

    @TestFx
    public void hideKeyboardFromANodeAroundTheField() {
        var field = new TextField();
        var box = new VBox(field);
        var other = new VBox();
        var hidden = new SimpleObjectProperty<Node>();
        FxPlatform.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(box, other), (root, owner) -> {
            MobileTheme.Host.setSystemHideKeyboard(hidden::set);
            try {
                field.requestFocus();
                owner.set(field);
                InputTraits.hideKeyboard(other);
                assertNull(hidden.get(), "not for a node beside the field");
                InputTraits.hideKeyboard(box);
                assertSame(field, hidden.get(), "the host gets the field");
            } finally {
                MobileTheme.Host.setSystemHideKeyboard(null);
            }
        }));
    }

    @TestFx
    public void clearFocusMovesItToTheRoot() {
        var field = new TextField();
        var box = new VBox(field);
        var other = new VBox();
        FxPlatform.runAndWait(() -> withKeyboard(MobileOs.IOS, new VBox(box, other), (root, owner) -> {
            field.requestFocus();
            InputTraits.clearFocus(other);
            assertSame(field, root.getScene().getFocusOwner(), "not for a node beside the field");
            InputTraits.clearFocus(box);
            assertSame(root, root.getScene().getFocusOwner(), "the root takes it from a node around the field");
        }));
    }

    private static void showAndHide(MobileRoot root, SimpleObjectProperty<Node> owner, TextField field, boolean done) {
        field.requestFocus();
        owner.set(field);
        root.applyKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
        assertSame(field, root.getScene().getFocusOwner());
        if (done) {
            owner.set(null);
        }
        root.applyKeyboard(0, Duration.ZERO, Motion.STANDARD);
    }

    private static void withKeyboard(MobileOs platform, Node content, BiConsumer<MobileRoot, SimpleObjectProperty<Node>> test) {
        var before = MobileTheme.getPlatform();
        var owner = new SimpleObjectProperty<Node>();
        MobileTheme.setPlatform(platform);
        MobileTheme.Host.setSystemKeyboardOwner(owner);
        try {
            var root = new MobileRoot(content);
            new Scene(root, 400, 800);
            test.accept(root, owner);
        } finally {
            MobileTheme.Host.setSystemKeyboardOwner(null);
            MobileTheme.setPlatform(before);
        }
    }

    private static final double KEYBOARD = 300;

}
