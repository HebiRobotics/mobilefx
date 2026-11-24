package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.OnScreenKeyboard;

/**
 * DesktopKeyboard's keys as an OnScreenKeyboard, one per MobileRoot, shown over the root of the keyboard's node across
 * its width with its top where the root's keyboard overlap puts it, so it moves with the lift. It goes once the
 * overlap is back at 0 after a hide.
 *
 * @author Florian Enner
 * @since 24 Nov 2026
 */
final class OnScreenKeyboardView implements KeyboardView {

    @Override
    public void show(Keys keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory) {
        Node owner = TextInput.keyboardOwnerProperty().get();
        MobileRoot root = owner == null ? null : MobileRoot.of(owner);
        Overlay overlay = root == null ? null
                : (Overlay) root.getProperties().computeIfAbsent(Overlay.class, key -> new Overlay(root));
        if (shown != null && shown != overlay) {
            shown.remove();
        }
        shown = overlay;
        if (overlay != null) {
            overlay.show(keys, returnKey, capitalization, accessory);
        }
    }

    @Override
    public void hide() {
        if (shown != null) {
            shown.hide();
            shown = null;
        }
    }

    @Override
    public double height() {
        return shown == null ? 0 : shown.keysHeight();
    }

    // Shifted at the start of what the capitalization makes upper case: the text, a word or a sentence
    static boolean startsUpperCase(Capitalization capitalization, String before) {
        String trimmed = before.stripTrailing();
        boolean afterSpace = trimmed.length() < before.length();
        return switch (capitalization) {
            case NONE -> false;
            case CHARACTERS -> true;
            case WORDS -> trimmed.isEmpty() || afterSpace;
            case SENTENCES -> trimmed.isEmpty() || afterSpace && SENTENCE_ENDS.indexOf(trimmed.charAt(trimmed.length() - 1)) >= 0;
        };
    }

    private static final class Overlay extends Region {

        Overlay(MobileRoot root) {
            this.root = root;
            setPickOnBounds(false);
            keyboard.setOnType(typed -> {
                DesktopKeyboard.type(typed);
                shiftAfterEdit();
            });
            keyboard.setOnDelete(() -> {
                DesktopKeyboard.delete();
                shiftAfterEdit();
            });
            keyboard.setOnReturn(DesktopKeyboard::enter);
            keyboard.setOnDone(DesktopKeyboard::done);
            // its first layout gives it its height, which the overlap waits for
            keyboard.heightProperty().addListener(obs -> Platform.runLater(DesktopKeyboard::resized));
            getChildren().add(keyboard);
        }

        void show(Keys keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory) {
            this.capitalization = capitalization;
            hiding = false;
            // before the keys, which lock the shift for CHARACTERS
            keyboard.setShifted(startsUpperCase(capitalization, DesktopKeyboard.beforeCaret()));
            keyboard.setKeys(keys);
            keyboard.setReturnKey(returnKey);
            keyboard.setAccessory(accessory);
            if (getParent() == null) {
                root.keyboardOverlapProperty().addListener(moved);
                root.showSystemOverlay(this);
            }
        }

        void hide() {
            hiding = true;
            if (root.getKeyboardOverlap() <= 0) {
                remove();
            }
        }

        void remove() {
            hiding = false;
            root.keyboardOverlapProperty().removeListener(moved);
            root.hideSystemOverlay(this);
        }

        // [scene px] at the root's width
        double keysHeight() {
            return keyboard.prefHeight(root.getWidth());
        }

        // on, never off, so a shift the user set or locked stays
        private void shiftAfterEdit() {
            if (startsUpperCase(capitalization, DesktopKeyboard.beforeCaret())) {
                keyboard.setShifted(true);
            }
        }

        private void moved() {
            requestLayout();
            if (hiding && root.getKeyboardOverlap() <= 0) {
                remove();
            }
        }

        @Override
        protected void layoutChildren() {
            double width = getWidth();
            keyboard.resizeRelocate(0, snapPositionY(getHeight() - root.getKeyboardOverlap()), width, keyboard.prefHeight(width));
        }

        private final MobileRoot root;
        private final OnScreenKeyboard keyboard = new OnScreenKeyboard();
        private final InvalidationListener moved = obs -> moved();
        private Capitalization capitalization = Capitalization.NONE;
        private boolean hiding; // until the overlap is back at 0

    }

    private static final String SENTENCE_ENDS = ".!?";

    // FX thread only
    private Overlay shown; // the root's that has the keys up

}
