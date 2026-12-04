package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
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
 * The phone's software keyboard drawn in the scene, for a desktop without one. In the Cupertino skin it is the iPhone's
 * keyboard. In the Material skin it is Gboard. Each comes in the layout of its keys, with their pages of digits and
 * symbols. It is only the keys. It passes what they type to its callbacks and leaves the text, the focus, and its own
 * motion to its host.
 * <p>
 * Its pref height is the keyboard's at its width, portrait in a scene taller than wide and landscape otherwise. The
 * iPhone's prediction bar and Gboard's toolbar are included as empty strips, Gboard's navigation bar is not. Laid out
 * taller, it draws at its bottom and lets the touches above it through, so it can be shown with
 * MobileRoot.showSystemOverlay. On a tablet with an owner node, the iPad's number, decimal, and phone pads show in a
 * popover at that node instead.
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
     * shows none and has no height. CHARACTERS starts caps locked.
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
     * The language whose letters the keys show, as the phone's keyboard for it, such as German's QWERTZ or Swedish's
     * Å Ö Ä. The JVM's default locale by default and for null. The globe key sets the next of the locales.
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
     * The languages the globe key cycles through in order. The globe shows with two or more. Empty by default, which
     * means only the locale.
     */
    public final ObservableList<Locale> getLocales() {
        return locales;
    }

    /**
     * Whether iOS's accessory with Done sits over the keys, a strip that adds to the height. The host sets it as
     * {@link InputTraits#setKeyboardAccessory} says. Off by default, Gboard has none.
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
     * The node the keys type into. In a tablet's scene the iPad's number, decimal, and phone pads point at it from a
     * popover, as UIKit shows them at the field's caret. Null by default, where those pads dock as the iPhone's do. A
     * new owner node opens the keys on their first page.
     */
    public final ObjectProperty<Node> ownerNodeProperty() {
        return ownerNode;
    }

    public final Node getOwnerNode() {
        return ownerNode.get();
    }

    public final void setOwnerNode(Node value) {
        ownerNode.set(value);
    }

    /**
     * Whether its keys show in a popover at the owner node rather than docked at its bottom. The skin decides this for
     * its keys and scene. It stays true while the popover shrinks into its arrow's tip once the owner node is null. The
     * popover covers no room at the bottom, so the pref height is then 0. A tap outside it calls onDone.
     */
    public final ReadOnlyBooleanProperty popupShowingProperty() {
        return popupShowing.getReadOnlyProperty();
    }

    public final boolean isPopupShowing() {
        return popupShowing.get();
    }

    void setPopupShowing(boolean value) {
        popupShowing.set(value);
    }

    /**
     * Whether the letters type in upper case. The host sets it for capitalization, and CHARACTERS sets it on with caps
     * lock. The shift key toggles it, a double tap locks it, and a typed letter turns it off unless locked.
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
     * Called at the touch of the delete key and again while it is held, as the platform's repeat, until the release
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
     * Called on a tap of the accessory's Done, and on a tap outside the iPad's popover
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

    // a key's text, shifted as the keys show it. A letter then turns the shift off unless locked.
    void type(String text) {
        type(text, text.length() == 1 && Character.isLetter(text.charAt(0)));
    }

    // a letter key's text, AZERTY's ' among them
    void type(String text, boolean letter) {
        var locale = getLocale() != null ? getLocale() : Locale.getDefault();
        String typed = letter && isShifted() ? shifted(text, locale) : text;
        if (letter && !capsLock.get()) {
            setShifted(false);
        }
        if (getOnType() != null) {
            getOnType().accept(typed);
        }
    }

    // The letter in the locale's upper case. The letter itself where that is more than one letter, as ß's SS.
    // AZERTY's ' becomes ?, as in LatinIME's rowkeys_azerty3.
    static String shifted(String letter, Locale locale) {
        if (letter.equals("'")) {
            return "?";
        }
        String upper = letter.toUpperCase(locale);
        return upper.codePointCount(0, upper.length()) == 1 ? upper : letter;
    }

    // a tap toggles the shift, and the second of a double tap locks it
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

    // the globe's: the locale after the shown one, or the first for one not among them
    void nextLocale() {
        if (locales.size() > 1) {
            setLocale(locales.get((locales.indexOf(getLocale()) + 1) % locales.size()));
        }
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
    private final ObservableList<Locale> locales = FXCollections.observableArrayList();
    private final BooleanProperty accessory = new SimpleBooleanProperty(this, "accessory");
    private final ObjectProperty<Node> ownerNode = new SimpleObjectProperty<>(this, "ownerNode");
    private final ReadOnlyBooleanWrapper popupShowing = new ReadOnlyBooleanWrapper(this, "popupShowing");
    private final BooleanProperty shifted = new SimpleBooleanProperty(this, "shifted");
    private final ObjectProperty<Consumer<String>> onType = new SimpleObjectProperty<>(this, "onType");
    private final ObjectProperty<Runnable> onDelete = new SimpleObjectProperty<>(this, "onDelete");
    private final ObjectProperty<Runnable> onReturn = new SimpleObjectProperty<>(this, "onReturn");
    private final ObjectProperty<Runnable> onDone = new SimpleObjectProperty<>(this, "onDone");
    private final BooleanProperty capsLock = new SimpleBooleanProperty(this, "capsLock");

}
