/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.OnScreenKeyboard;

import java.util.List;
import java.util.Locale;

/**
 * DesktopKeyboard's keys as an OnScreenKeyboard, one per MobileRoot, shown over the outermost root of the keyboard's
 * node across its width, Gboard's between the safe area's sides, with its top where the root's keyboard overlap puts
 * it, so it moves with the lift. It goes once the overlap is back at 0 after a hide. Keys that the skin shows in a
 * popover at the node get the whole root and no overlap, and go once they shrank away.
 *
 * @author Florian Enner
 * @since 24 Nov 2026
 */
final class OnScreenKeyboardView implements KeyboardView {

    @Override
    public void show(Keys keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory) {
        Node owner = TextInput.keyboardOwnerProperty().get();
        MobileRoot root = outermost(owner);
        Overlay overlay = root == null ? null
                : (Overlay) root.getProperties().computeIfAbsent(Overlay.class, key -> new Overlay(root));
        if (shown != null && shown != overlay) {
            shown.remove();
        }
        shown = overlay;
        if (overlay != null) {
            overlay.show(owner, keys, returnKey, capitalization, accessory);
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
    public void textChanged() {
        if (shown != null) {
            shown.shiftAfterEdit();
        }
    }

    @Override
    public double height() {
        return shown == null ? 0 : shown.keysHeight();
    }

    @Override
    public boolean popover() {
        return shown != null && shown.keyboard.isPopupShowing();
    }

    @Override
    public boolean holds(Node node) {
        for (Node at = node; shown != null && at != null; at = at.getParent()) {
            if (at == shown.keyboard) {
                return true;
            }
        }
        return false;
    }

    // the root the host posts the overlap to, not one nested in it
    private static MobileRoot outermost(Node node) {
        MobileRoot outer = null;
        for (var root = MobileRoot.of(node); root != null; root = MobileRoot.of(root.getParent())) {
            outer = root;
        }
        return outer;
    }

    // Shifted at the start of what the capitalization makes upper case: the text, a word or a sentence, also a line
    static boolean startsUpperCase(Capitalization capitalization, String before) {
        String trimmed = before.stripTrailing();
        boolean afterSpace = trimmed.length() < before.length();
        return switch (capitalization) {
            case NONE -> false;
            case CHARACTERS -> true;
            case WORDS -> trimmed.isEmpty() || afterSpace;
            case SENTENCES -> trimmed.isEmpty() || afterSpace && (SENTENCE_ENDS.indexOf(trimmed.charAt(trimmed.length() - 1)) >= 0
                    || before.indexOf('\n', trimmed.length()) >= 0);
        };
    }

    private static final class Overlay extends Region {

        Overlay(MobileRoot root) {
            this.root = root;
            setPickOnBounds(false);
            List<Locale> locales = DesktopKeyboard.locales();
            if (!locales.isEmpty()) {
                keyboard.setLocale(locales.get(0));
                keyboard.getLocales().setAll(locales);
            }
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
            keyboard.shiftedProperty().addListener((obs, was, now) -> userShifted = now);
            // its first layout gives it its height, which the overlap waits for, its skin whether it is a popover
            keyboard.heightProperty().addListener(obs -> Platform.runLater(DesktopKeyboard::resized));
            keyboard.popupShowingProperty().addListener(obs -> {
                requestLayout();
                Platform.runLater(DesktopKeyboard::resized);
                if (hiding && !keyboard.isPopupShowing()) {
                    remove();
                }
            });
            getChildren().add(keyboard);
        }

        void show(Node owner, Keys keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory) {
            this.capitalization = capitalization;
            // a new field starts from its capitalization, with only the caps lock the skin keeps, a tap on the same one
            // keeps the user's shift
            if (owner != keyboard.getOwnerNode()) {
                keyboard.setOwnerNode(owner);
                userShifted = keyboard.isShifted();
            }
            hiding = false;
            // before the keys, which lock the shift for CHARACTERS
            shiftAfterEdit();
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
            if (keyboard.isPopupShowing()) {
                // it shrinks into its arrow's tip, after which it is no popover and goes
                keyboard.setOwnerNode(null);
            } else if (root.getKeyboardOverlap() <= 0) {
                remove();
            }
        }

        void remove() {
            hiding = false;
            root.keyboardOverlapProperty().removeListener(moved);
            root.hideSystemOverlay(this);
            keyboard.setOwnerNode(null);
        }

        // [scene px] at the root's width, 0 for a popover
        double keysHeight() {
            return keyboard.prefHeight(root.getWidth());
        }

        // on and off as the capitalization says, unless the user set or locked the shift
        void shiftAfterEdit() {
            if (!userShifted) {
                keyboard.setShifted(startsUpperCase(capitalization, DesktopKeyboard.beforeCaret()));
                userShifted = false;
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
            if (keyboard.isPopupShowing()) {
                keyboard.resizeRelocate(0, 0, width, getHeight());
                return;
            }
            // Gboard's across the safe area, in landscape beside the S20's cutout and navigation bar, the iPhone's
            // frame across the screen
            Insets safeArea = MobileTheme.getSystemSafeArea();
            boolean across = safeArea == null || MobileTheme.getPlatform() == MobileOs.IOS;
            double left = across ? 0 : safeArea.getLeft();
            double keysWidth = across ? width : width - left - safeArea.getRight();
            keyboard.resizeRelocate(left, snapPositionY(getHeight() - root.getKeyboardOverlap()), keysWidth,
                    keyboard.prefHeight(keysWidth));
        }

        private final MobileRoot root;
        private final OnScreenKeyboard keyboard = new OnScreenKeyboard();
        private final InvalidationListener moved = obs -> moved();
        private Capitalization capitalization = Capitalization.NONE;
        private boolean hiding; // until the overlap is back at 0
        private boolean userShifted; // by the shift key or CHARACTERS, not by the capitalization

    }

    private static final String SENTENCE_ENDS = ".!?";

    // FX thread only
    private Overlay shown; // the root's that has the keys up

}
