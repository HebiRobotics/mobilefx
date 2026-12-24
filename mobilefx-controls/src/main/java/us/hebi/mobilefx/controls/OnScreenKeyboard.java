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
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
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
        keyboardType.addListener((obs, previous, now) -> {
            capsLock.set(now == KeyboardType.CHARACTERS);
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
    public final ObjectProperty<KeyboardType> keyboardTypeProperty() {
        return keyboardType;
    }

    public final KeyboardType getKeyboardType() {
        return keyboardType.get();
    }

    public final void setKeyboardType(KeyboardType value) {
        keyboardType.set(value);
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
     * Whether a strip with a Done button shows above the keys, like the input accessory on iOS. The strip adds to the
     * height. The host sets this value according to {@link InputTraits#setKeyboardDoneBar}. The default is false. The
     * Material skin ignores it, because Gboard has no such strip.
     */
    public final BooleanProperty doneBarShowingProperty() {
        return doneBarShowing;
    }

    public final boolean isDoneBarShowing() {
        return doneBarShowing.get();
    }

    public final void setDoneBarShowing(boolean value) {
        doneBarShowing.set(value);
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
    public final ReadOnlyBooleanProperty popoverShowingProperty() {
        return popoverShowing.getReadOnlyProperty();
    }

    public final boolean isPopoverShowing() {
        return popoverShowing.get();
    }

    void setPopoverShowing(boolean value) {
        popoverShowing.set(value);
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
        if (value && getKeyboardType() == KeyboardType.CHARACTERS) {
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
        String typed = letter && isShifted() ? toUpperCase(text, locale) : text;
        if (letter && !capsLock.get()) {
            setShifted(false);
        }
        if (getOnType() != null) {
            getOnType().accept(typed);
        }
    }

    // The letter in upper case for the locale. A letter with more than one upper case letter stays as it is, such as ß
    // with SS. The ' of AZERTY becomes ?, like in rowkeys_azerty3 of LatinIME.
    static String toUpperCase(String letter, Locale locale) {
        if (letter.equals("'")) {
            return "?";
        }
        String upper = letter.toUpperCase(locale);
        return upper.codePointCount(0, upper.length()) == 1 ? upper : letter;
    }

    // a tap toggles the shift, and the second tap of a double tap turns on caps lock
    void updateShift(int clickCount) {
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

    // Called by the globe key. Switches to the locale after the current one, or to the first if the current one is not
    // in the list.
    void selectNextLocale() {
        if (locales.size() > 1) {
            setLocale(locales.get((locales.indexOf(getLocale()) + 1) % locales.size()));
        }
    }

    void fireDelete() {
        if (getOnDelete() != null) {
            getOnDelete().run();
        }
    }

    void fireReturn() {
        if (getOnReturn() != null) {
            getOnReturn().run();
        }
    }

    void fireDone() {
        if (getOnDone() != null) {
            getOnDone().run();
        }
    }

    // for a scene without the theme's stylesheet
    @Override
    protected Skin<?> createDefaultSkin() {
        return MobileTheme.getPlatform().isIos()
                ? new CupertinoOnScreenKeyboardSkin(this)
                : new MaterialOnScreenKeyboardSkin(this);
    }

    private final ObjectProperty<KeyboardType> keyboardType = new SimpleObjectProperty<>(this, "keyboardType");
    private final ObjectProperty<ReturnKey> returnKey = new SimpleObjectProperty<>(this, "returnKey", ReturnKey.DEFAULT);
    private final ObjectProperty<Locale> locale = new SimpleObjectProperty<>(this, "locale", Locale.getDefault());
    private final ObservableList<Locale> locales = FXCollections.observableArrayList();
    private final BooleanProperty doneBarShowing = new SimpleBooleanProperty(this, "doneBarShowing");
    private final ObjectProperty<Node> ownerNode = new SimpleObjectProperty<>(this, "ownerNode");
    private final ReadOnlyBooleanWrapper popoverShowing = new ReadOnlyBooleanWrapper(this, "popoverShowing");
    private final BooleanProperty shifted = new SimpleBooleanProperty(this, "shifted");
    private final ObjectProperty<Consumer<String>> onType = new SimpleObjectProperty<>(this, "onType");
    private final ObjectProperty<Runnable> onDelete = new SimpleObjectProperty<>(this, "onDelete");
    private final ObjectProperty<Runnable> onReturn = new SimpleObjectProperty<>(this, "onReturn");
    private final ObjectProperty<Runnable> onDone = new SimpleObjectProperty<>(this, "onDone");
    private final BooleanProperty capsLock = new SimpleBooleanProperty(this, "capsLock");

}
