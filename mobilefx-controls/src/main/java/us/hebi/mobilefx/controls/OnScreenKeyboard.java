package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * The phone's software keyboard drawn in the scene, for a desktop without one: the iPhone's keyboard in the Cupertino
 * skin and Gboard's in the Material skin, in the layout of its keys, with their pages of digits and symbols. It is only
 * the keys: it hands what they type to its callbacks and leaves the text, the focus and its own motion to its host. Its
 * pref height is the keyboard's at its width, portrait in a scene taller than wide and landscape otherwise, the iPhone's
 * prediction bar and Gboard's toolbar included as empty strips, Gboard's navigation bar not. Laid out taller, it draws
 * at its bottom and lets the touches above it through, so it can be shown with MobileRoot.showSystemOverlay. On a
 * tablet with an anchor, the iPad's number, decimal and phone pads show in a popover at the anchor instead.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class OnScreenKeyboard extends Control {

    public OnScreenKeyboard() {
        getStyleClass().add("on-screen-keyboard");
        setFocusTraversable(false);
        setPickOnBounds(false);
        keys.addListener((obs, previous, now) -> {
            capsLock.set(now == Keys.CHARACTERS);
            if (capsLock.get()) {
                setShifted(true);
            }
        });
        shifted.addListener((obs, was, now) -> {
            if (!now) {
                capsLock.set(false);
            }
        });
    }

    /**
     * The keys it shows, as the phone shows them for a node with these InputTraits keys. NONE or null, the default,
     * shows none and has no height. CHARACTERS starts caps locked
     */
    public final ObjectProperty<Keys> keysProperty() {
        return keys;
    }

    public final Keys getKeys() {
        return keys.get();
    }

    public final void setKeys(Keys value) {
        keys.set(value);
    }

    /**
     * The return key, DEFAULT by default
     */
    public final ObjectProperty<ReturnKey> returnKeyProperty() {
        return returnKey;
    }

    public final ReturnKey getReturnKey() {
        return returnKey.get();
    }

    public final void setReturnKey(ReturnKey value) {
        returnKey.set(value);
    }

    /**
     * The language whose letters the keys show, as the phone's keyboard for it, e.g. German's QWERTZ or Swedish's Å Ö Ä.
     * The JVM's default locale by default and for null
     */
    public final ObjectProperty<Locale> localeProperty() {
        return locale;
    }

    public final Locale getLocale() {
        return locale.get();
    }

    public final void setLocale(Locale value) {
        locale.set(value);
    }

    /**
     * Whether iOS's accessory with Done sits over the keys, a strip that adds to the height, which the host sets as
     * {@link InputTraits#setKeyboardAccessory} says. Off by default, Gboard has none
     */
    public final BooleanProperty accessoryProperty() {
        return accessory;
    }

    public final boolean isAccessory() {
        return accessory.get();
    }

    public final void setAccessory(boolean value) {
        accessory.set(value);
    }

    /**
     * The node the keys type into, which the iPad's number, decimal and phone pads point at from a popover in a
     * tablet's scene, as UIKit shows them at the field's caret. Null by default, where those pads dock as the iPhone's
     */
    public final ObjectProperty<Node> anchorProperty() {
        return anchor;
    }

    public final Node getAnchor() {
        return anchor.get();
    }

    public final void setAnchor(Node value) {
        anchor.set(value);
    }

    /**
     * Whether its keys show in a popover at the anchor rather than docked at its bottom, which the skin decides for
     * its keys and scene. The popover covers no room at the bottom, so the pref height is then 0, and a tap outside it
     * calls onDone
     */
    public final ReadOnlyBooleanProperty popoverProperty() {
        return popover.getReadOnlyProperty();
    }

    public final boolean isPopover() {
        return popover.get();
    }

    void setPopover(boolean value) {
        popover.set(value);
    }

    /**
     * Whether the letters type in upper case, which the host sets for capitalization, set on with CHARACTERS caps locked.
     * The shift key toggles it, a double tap locks it, and a typed letter turns it off unless locked
     */
    public final BooleanProperty shiftedProperty() {
        return shifted;
    }

    public final boolean isShifted() {
        return shifted.get();
    }

    public final void setShifted(boolean value) {
        shifted.set(value);
        if (value && getKeys() == Keys.CHARACTERS) {
            capsLock.set(true);
        }
    }

    /**
     * Called with the text of a key, in upper case while shifted
     */
    public final ObjectProperty<Consumer<String>> onTypeProperty() {
        return onType;
    }

    public final Consumer<String> getOnType() {
        return onType.get();
    }

    public final void setOnType(Consumer<String> handler) {
        onType.set(handler);
    }

    /**
     * Called on a tap of the delete key
     */
    public final ObjectProperty<Runnable> onDeleteProperty() {
        return onDelete;
    }

    public final Runnable getOnDelete() {
        return onDelete.get();
    }

    public final void setOnDelete(Runnable handler) {
        onDelete.set(handler);
    }

    /**
     * Called on a tap of the return key
     */
    public final ObjectProperty<Runnable> onReturnProperty() {
        return onReturn;
    }

    public final Runnable getOnReturn() {
        return onReturn.get();
    }

    public final void setOnReturn(Runnable handler) {
        onReturn.set(handler);
    }

    /**
     * Called on a tap of the accessory's Done, and on one outside the popover
     */
    public final ObjectProperty<Runnable> onDoneProperty() {
        return onDone;
    }

    public final Runnable getOnDone() {
        return onDone.get();
    }

    public final void setOnDone(Runnable handler) {
        onDone.set(handler);
    }

    // a key's text, shifted as the keys show it, after which a letter takes the shift off unless locked
    void type(String text) {
        boolean letter = text.length() == 1 && Character.isLetter(text.charAt(0));
        String typed = letter && isShifted() ? text.toUpperCase() : text;
        if (letter && !capsLock.get()) {
            setShifted(false);
        }
        if (getOnType() != null) {
            getOnType().accept(typed);
        }
    }

    // a tap toggles the shift, the second of a double tap locks it
    void shift(int clickCount) {
        if (clickCount >= 2) {
            setShifted(true);
            capsLock.set(true);
        } else {
            shifted.set(!isShifted());
        }
    }

    // locked by a double tap on shift or by CHARACTERS
    BooleanProperty capsLockProperty() {
        return capsLock;
    }

    boolean isCapsLock() {
        return capsLock.get();
    }

    void delete() {
        if (getOnDelete() != null) {
            getOnDelete().run();
        }
    }

    void enter() {
        if (getOnReturn() != null) {
            getOnReturn().run();
        }
    }

    void done() {
        if (getOnDone() != null) {
            getOnDone().run();
        }
    }

    // for a scene without the theme's stylesheet
    @Override
    protected Skin<?> createDefaultSkin() {
        return MobileTheme.getPlatform() == MobileOs.IOS
                ? new CupertinoOnScreenKeyboardSkin(this)
                : new MaterialOnScreenKeyboardSkin(this);
    }

    private final ObjectProperty<Keys> keys = new SimpleObjectProperty<>(this, "keys");
    private final ObjectProperty<ReturnKey> returnKey = new SimpleObjectProperty<>(this, "returnKey", ReturnKey.DEFAULT);
    private final ObjectProperty<Locale> locale = new SimpleObjectProperty<>(this, "locale", Locale.getDefault());
    private final BooleanProperty accessory = new SimpleBooleanProperty(this, "accessory");
    private final ObjectProperty<Node> anchor = new SimpleObjectProperty<>(this, "anchor");
    private final ReadOnlyBooleanWrapper popover = new ReadOnlyBooleanWrapper(this, "popover");
    private final BooleanProperty shifted = new SimpleBooleanProperty(this, "shifted");
    private final ObjectProperty<Consumer<String>> onType = new SimpleObjectProperty<>(this, "onType");
    private final ObjectProperty<Runnable> onDelete = new SimpleObjectProperty<>(this, "onDelete");
    private final ObjectProperty<Runnable> onReturn = new SimpleObjectProperty<>(this, "onReturn");
    private final ObjectProperty<Runnable> onDone = new SimpleObjectProperty<>(this, "onDone");
    private final BooleanProperty capsLock = new SimpleBooleanProperty(this, "capsLock");

}
