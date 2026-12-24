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
 * A software keyboard that is drawn by JavaFX, meant for desktop and kiosk apps where the system has no software
 * keyboard. The Cupertino skin looks like the keyboard of the iPhone, and the Material skin looks like Gboard. Both
 * have the letter layouts of many languages, as well as pages for digits and symbols.
 * <p>
 * The control only consists of the keys. It passes the typed text to the callbacks, and the host is responsible for the
 * text, the focus, and the animation of the keyboard.
 * <p>
 * The pref height is the height of the native keyboard at the current width. The keyboard uses the portrait layout if
 * the scene is taller than wide, and the landscape layout otherwise. The height includes empty strips for the
 * prediction bar of the iPhone and for the toolbar of Gboard, but not the navigation bar below Gboard. A taller control
 * draws the keys at the bottom and lets touches above them through, so it can be shown with
 * {@link MobileRoot#showSystemOverlay}.
 * <p>
 * On a tablet with the Cupertino skin, the number, decimal, and phone pads show in a popover at the owner node, like on
 * the iPad.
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
     * The type of the keys, with the same values that InputTraits uses for the keyboard of the phone. NONE or null
     * shows no keys and has no height, which is the default. CHARACTERS starts with caps lock.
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
     * The type of the return key. The default is DEFAULT.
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
     * The language of the letter layout, e.g., QWERTZ for German or the additional keys Å Ö Ä for Swedish. The default
     * is the default locale of the JVM, which is also used for null. The globe key switches to the next entry in
     * {@link #getLocales}.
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
     * The languages that the globe key cycles through in order. The globe key only shows if there are at least two. The
     * default is empty, so the keyboard only uses {@link #localeProperty}.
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
     * The node that the keys type into. Setting a different node opens the keys on the first page. In a tablet scene
     * the Cupertino skin shows the number, decimal, and phone pads in a popover that points at this node, like UIKit
     * does at the caret of the field. The default is null, which docks these pads at the bottom like on the iPhone.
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
     * Whether the keys show in a popover at the owner node instead of being docked at the bottom. The skin decides this
     * based on the keys and the scene. The popover does not cover the bottom of the scene, so the pref height is 0. A
     * tap outside of the popover calls {@link #onDoneProperty}.
     * <p>
     * Setting the owner node to null closes the popover with an animation. The value stays true until the animation is
     * done.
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
     * Whether letters are typed in upper case. The host sets this for automatic capitalization, and CHARACTERS turns it
     * on together with caps lock. A tap on the shift key toggles it, and a double tap turns on caps lock. Typing a
     * letter turns it off unless caps lock is on.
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
     * Called with the text of the key that was typed. Letters are in upper case while {@link #shiftedProperty} is true.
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
     * Called when the delete key is touched, and repeatedly while it is held. The timing of the repeats matches the
     * platform.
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
     * Called when the return key is tapped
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
     * Called when the Done button of the accessory is tapped, and for a tap outside of the popover on a tablet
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

    // types the text of a key in the current case, and a letter then turns off the shift unless caps lock is on
    void type(String text) {
        type(text, text.length() == 1 && Character.isLetter(text.charAt(0)));
    }

    // letter is true for all letter keys, which includes the ' of AZERTY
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

    // turned on by a double tap on shift or by CHARACTERS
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

    // for a scene without the stylesheet of the theme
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
