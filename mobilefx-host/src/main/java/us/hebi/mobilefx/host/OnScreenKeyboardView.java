package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.OnScreenKeyboard;

import java.util.List;
import java.util.Locale;

/**
 * Shows the keys of DesktopKeyboard as an OnScreenKeyboard. Each MobileRoot has one keyboard, which is shown on top of
 * the outermost root of the node. The keys are as wide as the root on iOS. The keys of Gboard stay inside the safe area
 * on both sides.
 * <p>
 * The keyboard overlap of the root sets the top of the keys, so the keys move together with the content. After a hide,
 * the keys are removed once the overlap is back at 0. Keys in a popover next to the node get the whole root and have no
 * overlap. They are removed once the popover has shrunk away.
 *
 * @author Florian Enner
 * @since 24 Nov 2026
 */
final class OnScreenKeyboardView implements KeyboardView {

    @Override
    public void show(KeyboardType keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory) {
        Node owner = TextInput.keyboardOwnerProperty().get();
        MobileRoot root = findOutermostRoot(owner);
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
    public void onTextChanged() {
        if (shown != null) {
            shown.updateAutoShift();
        }
    }

    @Override
    public double getHeight() {
        return shown == null ? 0 : shown.getKeysHeight();
    }

    @Override
    public boolean isPopover() {
        return shown != null && shown.keyboard.isPopoverShowing();
    }

    @Override
    public boolean isPartOfKeys(Node node) {
        for (Node at = node; shown != null && at != null; at = at.getParent()) {
            if (at == shown.keyboard) {
                return true;
            }
        }
        return false;
    }

    // the outermost root, since the host does not post the overlap to nested ones
    private static MobileRoot findOutermostRoot(Node node) {
        MobileRoot outer = null;
        for (var root = MobileRoot.of(node); root != null; root = MobileRoot.of(root.getParent())) {
            outer = root;
        }
        return outer;
    }

    // Whether shift is on because of the capitalization: at the start of the text, a word, or a sentence. For sentences
    // also at the start of a line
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
            List<Locale> locales = DesktopKeyboard.getLocales();
            if (!locales.isEmpty()) {
                keyboard.setLocale(locales.get(0));
                keyboard.getLocales().setAll(locales);
            }
            keyboard.setOnType(typed -> {
                DesktopKeyboard.type(typed);
                updateAutoShift();
            });
            keyboard.setOnDelete(() -> {
                DesktopKeyboard.delete();
                updateAutoShift();
            });
            keyboard.setOnReturn(DesktopKeyboard::enter);
            keyboard.setOnDone(DesktopKeyboard::dismiss);
            keyboard.shiftedProperty().addListener((obs, was, now) -> userShifted = now);
            // the overlap waits for the height from the first layout of the keyboard, and the skin decides whether the
            // keyboard is a popover
            keyboard.heightProperty().addListener(obs -> Platform.runLater(DesktopKeyboard::onViewResized));
            keyboard.popoverShowingProperty().addListener(obs -> {
                requestLayout();
                Platform.runLater(DesktopKeyboard::onViewResized);
                if (hiding && !keyboard.isPopoverShowing()) {
                    remove();
                }
            });
            getChildren().add(keyboard);
        }

        void show(Node owner, KeyboardType keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory) {
            this.capitalization = capitalization;
            // a new field starts with the shift from the capitalization, and only a caps lock is kept. A tap on the
            // same field keeps the shift set by the user
            if (owner != keyboard.getOwnerNode()) {
                keyboard.setOwnerNode(owner);
                userShifted = keyboard.isShifted();
            }
            hiding = false;
            // setKeyboardType locks the shift for CHARACTERS, so this has to run before it
            updateAutoShift();
            keyboard.setKeyboardType(keys);
            keyboard.setReturnKey(returnKey);
            keyboard.setDoneBarShowing(accessory);
            if (getParent() == null) {
                root.keyboardOverlapProperty().addListener(moved);
                root.showSystemOverlay(this);
            }
        }

        void hide() {
            hiding = true;
            if (keyboard.isPopoverShowing()) {
                // the popover shrinks into the tip of the arrow. It is no longer a popover after that and gets removed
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

        // [scene px] at the width of the root, 0 for a popover
        double getKeysHeight() {
            return keyboard.prefHeight(root.getWidth());
        }

        // turns shift on and off based on the capitalization, unless the user has set or locked it
        void updateAutoShift() {
            if (!userShifted) {
                keyboard.setShifted(startsUpperCase(capitalization, DesktopKeyboard.getTextBeforeCaret()));
                userShifted = false;
            }
        }

        private void onOverlapChanged() {
            requestLayout();
            if (hiding && root.getKeyboardOverlap() <= 0) {
                remove();
            }
        }

        @Override
        protected void layoutChildren() {
            double width = getWidth();
            if (keyboard.isPopoverShowing()) {
                keyboard.resizeRelocate(0, 0, width, getHeight());
                return;
            }
            // the keys of Gboard fill the safe area, in landscape next to the cutout and the navigation bar. The
            // keyboard frame of the iPhone fills the screen
            Insets safeArea = MobileTheme.getSystemSafeArea();
            boolean across = safeArea == null || MobileTheme.getPlatform().isIos();
            double left = across ? 0 : safeArea.getLeft();
            double keysWidth = across ? width : width - left - safeArea.getRight();
            keyboard.resizeRelocate(left, snapPositionY(getHeight() - root.getKeyboardOverlap()), keysWidth,
                    keyboard.prefHeight(keysWidth));
        }

        private final MobileRoot root;
        private final OnScreenKeyboard keyboard = new OnScreenKeyboard();
        private final InvalidationListener moved = obs -> onOverlapChanged();
        private Capitalization capitalization = Capitalization.NONE;
        private boolean hiding; // until the overlap is back at 0
        private boolean userShifted; // by the shift key or CHARACTERS, not by the capitalization

    }

    private static final String SENTENCE_ENDS = ".!?";

    // FX thread only
    private Overlay shown; // the overlay of the root that shows the keys

}
