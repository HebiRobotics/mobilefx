package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.InvalidationListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.CacheHint;
import javafx.scene.Scene;
import javafx.scene.control.SkinBase;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Draws the keys of an {@link OnScreenKeyboard} in rows on a panel at the bottom of the control. The platform skins
 * provide the rows for the keyboard type, page, and orientation, and the metrics that were measured for each layout.
 * The panel takes the touches between the keys, but touches above the panel go through.
 * <p>
 * A key types on a click, so a press that slides off the key types nothing. With fast typing, a second finger can touch
 * a key before the first one is released. The first key then types immediately, and the second key is held. A page key
 * shows the new page as soon as it is touched, and the key that is then under the finger is held.
 * <p>
 * A held key is drawn again with the pressed fill in a layer above the panel. If the key types one character, the
 * callout above it shows the character. All keys share these nodes, which move to the held key. This way a skin can
 * draw the panel as one cached texture. The slide of the keyboard only moves the texture, and a press does not change
 * it.
 * <p>
 * Holding a letter that has a long-press list shows the list instead of the callout. Dragging moves the highlight, and
 * the release types the highlighted entry, or nothing outside of the list.
 * <p>
 * The accessory on iOS adds a strip with Done above the keys. A skin can also show a layout as a popover, which is a
 * card with an arrow at the owner node of the control. The card is as high as the rows, and as wide as the rows at the
 * maximum pitch. A tap outside of the card calls onDone.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
@Reachable(resources = "keyboard-*.properties")
abstract class OnScreenKeyboardSkin extends SkinBase<OnScreenKeyboard> {

    /**
     * The pages of a layout: the letters or the pad, the digits and punctuation, further symbols, and the pad with
     * digits and operators in Gboard
     */
    enum KeyPage {LETTERS, NUMBERS, SYMBOLS, NUMPAD}

    enum Kind {LETTER, TEXT, SPACE, SHIFT, DELETE, ENTER, PAGE, GLOBE, INERT, GAP}

    /**
     * The letter layouts of LatinIME, and one of Gboard. The rows are counted from the top:
     * <ul>
     * <li>QWERTZ: y and z swapped for German</li>
     * <li>AZERTY: French</li>
     * <li>NORDIC: for the Nordic languages, one extra key on row 1 and two on row 2</li>
     * <li>SPANISH: for Spanish, one extra key on row 2</li>
     * <li>SWISS: QWERTZ with the extra keys of NORDIC</li>
     * <li>TURKISH: Türkçe-Q from Gboard with twelve keys on row 1</li>
     * </ul>
     */
    enum LetterLayout {QWERTY, QWERTZ, AZERTY, NORDIC, SPANISH, SWISS, TURKISH}

    /**
     * A key of a row. The width is in units of the pitch of the layout, and the look is a style class. A letter types
     * the text in the case of the shift key, and a text key types the text as it is. The text of the space key is only
     * the label. A page key shows its page, and the globe switches to the next locale. A gap is empty room without a
     * key. A mark is a small icon above the glyph.
     */
    record Key(Kind kind, String text, String sub, KeyPage page, double units, String look, String mark) {

        Key(Kind kind, String text, String sub, KeyPage page, double units, String look) {
            this(kind, text, sub, page, units, look, null);
        }

        Key withUnits(double units) {
            return new Key(kind, text, sub, page, units, look, mark);
        }

        Key withLook(String look) {
            return new Key(kind, text, sub, page, units, look, mark);
        }

        Key withSubText(String sub) {
            return new Key(kind, text, sub, page, units, look, mark);
        }

        Key withMark(String mark) {
            return new Key(kind, text, sub, page, units, look, mark);
        }

    }

    /**
     * The keyboard of a phone or a tablet. The tablet keyboard is used if the shorter side of the scene is at least
     * 600 px, same as sw600dp on Android. The landscape layout is used if the scene is wider than tall.
     */
    enum FormFactor {
        PHONE, PHONE_LANDSCAPE, TABLET, TABLET_LANDSCAPE;

        boolean isLandscape() {
            return this == PHONE_LANDSCAPE || this == TABLET_LANDSCAPE;
        }

        boolean isTablet() {
            return this == TABLET || this == TABLET_LANDSCAPE;
        }

    }

    /**
     * [scene px] the sizes for the rows of a layout: the strip above the rows, the height of the keys, the gap between
     * the rows, and the room below the last row. The pitch is the width without both sides, divided by the units of a
     * row, but at most maxPitch. The last value is the gap between keys.
     */
    record Metrics(double top, double keyHeight, double rowGap, double bottom, double side, double units, double maxPitch,
                   double gap) {

        double computeHeight(int rows) {
            return rows == 0 ? 0 : top + rows * keyHeight + (rows - 1) * rowGap + bottom;
        }

        double computePitch(double width) {
            return Math.min((width - 2 * side) / units, maxPitch);
        }

    }

    /**
     * [scene px] the sizes of the long-press list: the cell of an entry, the room around the cells, the gap between the
     * bottom of the list and the top of the key row, and the maximum number of columns. There are two orders, both in
     * rows from the bottom:
     * <ul>
     * <li>oneRow: the entries stay in order in rows of equal length, and the held letter is above the key. The cells
     * get narrower if they do not fit into the width of the keyboard.</li>
     * <li>otherwise the rows of LatinIME: the first entry is above the key, and the next ones go right and left of it
     * in turn</li>
     * </ul>
     */
    record AccentMetrics(double cellWidth, double cellHeight, double padX, double padY, double above, int columns,
                         boolean oneRow) {
    }

    /**
     * [scene px] a key in the room below the rows, in a square of the given size. The center is measured from the left
     * of the panel and from the bottom of the last row.
     */
    record KeyBelowRows(Key key, double centerX, double centerY, double size) {
    }

    static Key createLetterKey(String letter) {
        return new Key(Kind.LETTER, letter, null, null, 1, "letter");
    }

    // a key per letter
    static List<Key> createLetterKeys(String letters) {
        return letters.chars().mapToObj(letter -> createLetterKey(Character.toString(letter))).toList();
    }

    static Key createTextKey(String text) {
        return new Key(Kind.TEXT, text, null, null, 1, "letter");
    }

    // a key per character
    static List<Key> createTextKeys(String texts) {
        return texts.codePoints().mapToObj(text -> createTextKey(Character.toString(text))).toList();
    }

    // with the label, or with the icon of the space bar for null
    static Key createSpaceKey(String label) {
        return new Key(Kind.SPACE, label, null, null, 1, "space");
    }

    // the digit of a pad with the letters as the second text, or the empty string for none
    static Key createDigitKey(String digit, String letters) {
        return createTextKey(digit).withSubText(letters).withLook("letter pad");
    }

    static Key createShiftKey() {
        return new Key(Kind.SHIFT, null, null, null, 1, "special");
    }

    static Key createDeleteKey() {
        return new Key(Kind.DELETE, null, null, null, 1, "special");
    }

    static Key enter() {
        return new Key(Kind.ENTER, null, null, null, 1, "special");
    }

    static Key createPageKey(KeyPage page, String label) {
        return new Key(Kind.PAGE, label, null, page, 1, "special");
    }

    static Key createGlobeKey() {
        return new Key(Kind.GLOBE, null, null, null, 1, "letter");
    }

    // a key that does nothing, with the icon of that style class
    static Key createInertKey(String icon) {
        return new Key(Kind.INERT, icon, null, null, 1, "special");
    }

    static Key createGapKey(double units) {
        return new Key(Kind.GAP, null, null, null, units, "");
    }

    // [LatinIME] java/res/values/donottranslate.xml L81-125 and the KeyboardLayoutSet of the subtypes in method.xml.
    // Checks the language with the region first, then only the language.
    static LetterLayout getLatinLayout(Locale locale) {
        return switch (locale.getLanguage() + "-" + locale.getCountry()) {
            case "de-CH", "fr-CH", "it-CH" -> LetterLayout.SWISS;
            case "nl-BE" -> LetterLayout.AZERTY;
            case "fr-CA" -> LetterLayout.QWERTY;
            default -> switch (getLanguage(locale)) {
                case "de", "cs", "hr", "hu" -> LetterLayout.QWERTZ;
                case "fr" -> LetterLayout.AZERTY;
                case "da", "fi", "nb", "sv", "et" -> LetterLayout.NORDIC;
                case "es", "ca", "gl", "eu" -> LetterLayout.SPANISH;
                default -> LetterLayout.QWERTY;
            };
        };
    }

    // [LatinIME] keyspec_{nordic,swiss}_row1_11, _row2_10 and _row2_11 and keyspec_spanish_row2_10 of
    // tools/make-keyboard-text/res/values-<lang>/donottranslate-more-keys.xml. The first string has the extra key of
    // row 1, the second one the extra keys of row 2.
    static List<String> getExtraLetters(Locale locale) {
        return switch (locale.getLanguage() + "-" + locale.getCountry()) {
            case "fr-CH" -> List.of("è", "éà");
            default -> switch (getLanguage(locale)) {
                case "de", "it", "et" -> List.of("ü", "öä");
                case "sv", "fi" -> List.of("å", "öä");
                case "da" -> List.of("å", "æø");
                case "nb" -> List.of("å", "øæ");
                case "ca" -> List.of("", "ç");
                case "es", "gl", "eu" -> List.of("", "ñ");
                default -> List.of("", "");
            };
        };
    }

    // [LatinIME] rowkeys_<family>{1,2,3}.xml. The three letter rows of the layout with the extra keys, each one unit
    // wide.
    static List<List<Key>> createLetterRows(LetterLayout family, List<String> extra) {
        return switch (family) {
            case QWERTY -> List.of(createLetterKeys("qwertyuiop"), createLetterKeys("asdfghjkl"), createLetterKeys("zxcvbnm"));
            case QWERTZ -> List.of(createLetterKeys("qwertzuiop"), createLetterKeys("asdfghjkl"), createLetterKeys("yxcvbnm"));
            case AZERTY -> List.of(createLetterKeys("azertyuiop"), createLetterKeys("qsdfghjklm"), createLetterKeys("wxcvbn'"));
            case NORDIC -> List.of(createLetterKeys("qwertyuiop" + extra.get(0)), createLetterKeys("asdfghjkl" + extra.get(1)),
                    createLetterKeys("zxcvbnm"));
            case SPANISH -> List.of(createLetterKeys("qwertyuiop"), createLetterKeys("asdfghjkl" + extra.get(1)), createLetterKeys("zxcvbnm"));
            case SWISS -> List.of(createLetterKeys("qwertzuiop" + extra.get(0)), createLetterKeys("asdfghjkl" + extra.get(1)),
                    createLetterKeys("yxcvbnm"));
            // from Gboard
            case TURKISH -> List.of(createLetterKeys("qwertyuıopğü"), createLetterKeys("asdfghjklşi"), createLetterKeys("zxcvbnmöç"));
        };
    }

    // the language of the locale, with Norwegian as Bokmål like in LatinIME
    static String getLanguage(Locale locale) {
        return locale.getLanguage().equals("no") ? "nb" : locale.getLanguage();
    }

    // the language on the space key when there are several, such as DE
    static String getLanguageCode(Locale locale) {
        return getLanguage(locale).toUpperCase(Locale.ROOT);
    }

    // [LatinIME] keyboard-<lang>.properties, converted from tools/make-keyboard-text/res/values-<lang>/
    // donottranslate-more-keys.xml. The long-press lists of the letters in the order of LatinIME, with % at the place
    // of the hint of the key. Empty for languages without a file.
    static Map<String, List<String>> loadLatinAccents(Locale locale) {
        var lists = new HashMap<String, List<String>>();
        try (var in = OnScreenKeyboardSkin.class.getResourceAsStream("keyboard-" + getLanguage(locale) + ".properties")) {
            if (in != null) {
                var properties = new Properties();
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                properties.forEach((letter, list) -> lists.put((String) letter, List.of(((String) list).split(" "))));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return lists;
    }

    static List<Key> widen(List<Key> keys, double units) {
        return keys.stream().map(key -> key.withUnits(units)).toList();
    }

    // [pitch] fits the keys into the given number of units, with at most one unit for each key
    static List<Key> fitToUnits(List<Key> keys, int units) {
        return widen(keys, Math.min(1, (double) units / keys.size()));
    }

    // joins the lists of keys or rows into one
    @SafeVarargs
    static <T> List<T> join(List<? extends T>... lists) {
        var joined = new ArrayList<T>();
        for (var list : lists) {
            joined.addAll(list);
        }
        return joined;
    }

    // adds one character of the hints to each key, and none to the keys after the last character
    static List<Key> addHints(List<Key> keys, String hints) {
        var hinted = new ArrayList<Key>();
        for (int i = 0; i < keys.size(); i++) {
            hinted.add(i < hints.length() ? keys.get(i).withSubText(hints.substring(i, i + 1)) : keys.get(i));
        }
        return hinted;
    }

    OnScreenKeyboardSkin(OnScreenKeyboard control) {
        super(control);
        panel.getStyleClass().add("panel");
        panel.setManaged(false);
        panel.setCache(shouldCachePanel());
        arrow.getStyleClass().add("arrow");
        arrow.setManaged(false);
        arrow.setMouseTransparent(true);
        frame.getStyleClass().add("frame");
        frame.setManaged(false);
        frame.setAutoSizeChildren(false);
        frame.getTransforms().add(grown);
        LayoutHooks.install(frame, this::choosePopoverSide, null);
        dismiss.setManaged(false);
        press.getStyleClass().add("press");
        press.setManaged(false);
        press.setMouseTransparent(true);
        press.setVisible(false);
        pressGrown.xProperty().bind(grown.xProperty());
        pressGrown.yProperty().bind(grown.yProperty());
        pressGrown.pivotXProperty().bind(grown.pivotXProperty().subtract(press.layoutXProperty()));
        pressGrown.pivotYProperty().bind(grown.pivotYProperty().subtract(press.layoutYProperty()));
        press.getTransforms().add(pressGrown);
        callout.getStyleClass().add("callout");
        callout.setManaged(false);
        callout.setMouseTransparent(true);
        callout.setVisible(false);
        fade.getStyleClass().add("fade");
        fade.setManaged(false);
        fade.setMouseTransparent(true);
        fade.setVisible(false);
        accents.getStyleClass().add("accents");
        accents.setManaged(false);
        accents.setMouseTransparent(true);
        accents.setVisible(false);
        accents.getTransforms().add(accentsGrown);
        var check = new Region();
        check.getStyleClass().addAll("symbol", "done");
        done.getStyleClass().add("accessory-done");
        done.getChildren().add(check);
        done.setManaged(false);
        done.setPickOnBounds(false);
        done.setOnMouseClicked(event -> control.fireDone());
        registerChangeListener(control.keyboardTypeProperty(), obs -> {
            page = firstPage(getKeyboardType());
            rebuild();
        });
        registerChangeListener(control.returnKeyProperty(), obs -> rebuild());
        registerChangeListener(control.localeProperty(), obs -> rebuild());
        registerListChangeListener(control.getLocales(), change -> rebuild());
        registerChangeListener(control.shiftedProperty(), obs -> updateShift());
        registerChangeListener(control.capsLockProperty(), obs -> updateShift());
        registerChangeListener(control.doneBarShowingProperty(), obs -> {
            updatePartVisibility();
            control.requestLayout();
        });
        registerChangeListener(control.sceneProperty(), obs -> setScene(control.getScene()));
        registerChangeListener(control.ownerNodeProperty(), obs -> {
            if (!(control.isCapsLock() && keepsCapsLock())) {
                control.setShifted(false);
            }
            setOwner(control.getOwnerNode());
            aimed = false;
            updatePopover();
            if (dismissing == null) {
                openFirstPage();
            }
        });
        // reset everything for this skin, because the skin of the other theme may have set different values
        control.setPopoverShowing(false);
        control.pseudoClassStateChanged(POPOVER, false);
        control.pseudoClassStateChanged(LANDSCAPE, false);
        control.pseudoClassStateChanged(TABLET, false);
        page = firstPage(getKeyboardType());
        setOwner(control.getOwnerNode());
        setScene(control.getScene());
        rebuild();
    }

    /**
     * The first page of a layout when the keyboard opens
     */
    abstract KeyPage firstPage(KeyboardType keys);

    /**
     * The rows for the keys and the page, top to bottom
     */
    abstract List<List<Key>> rows(KeyboardType keys, KeyPage page, FormFactor form);

    abstract Metrics metrics(KeyboardType keys, FormFactor form);

    /**
     * The style class of the icon for the return key
     */
    abstract String getReturnIcon(ReturnKey returnKey);

    /**
     * [scene px] places the glyph and the second text of a key with the given size. The second text is below, beside,
     * or above the glyph. Each text is placed only once, because moving a child twice in a layout asks for another
     * layout.
     */
    abstract void layoutSub(Key key, Text glyph, Text sub, double width, double height);

    /**
     * The entries of the long-press list for the held letter in order, or empty for none
     */
    abstract List<String> accents(Key key);

    abstract AccentMetrics accentMetrics();

    /**
     * [s] how long a letter is held before its long-press list opens
     */
    abstract double accentHold();

    /**
     * [s] how long the delete key is held before it repeats, and the time between its repeats
     */
    abstract double getDeleteRepeatDelay();

    abstract double getDeleteRepeatInterval();

    /**
     * Whether caps lock stays on for a new owner node. A single shift is always reset.
     */
    boolean keepsCapsLock() {
        return false;
    }

    /**
     * The letter layout for the language on this platform. The default is the layout of LatinIME.
     */
    LetterLayout getLetterLayout(Locale locale) {
        return getLatinLayout(locale);
    }

    /**
     * The key below the rows of the page, null for none
     */
    KeyBelowRows getKeyBelowRows(KeyboardType keys, FormFactor form) {
        return null;
    }

    /**
     * Whether the layout shows in a popover at the owner node instead of docked at the bottom
     */
    boolean isPopover(KeyboardType keys, FormFactor form) {
        return false;
    }

    /**
     * Whether the keys fade under the long-press list
     */
    boolean fadesKeys() {
        return false;
    }

    /**
     * The duration of the grow animation of the long-press list, zero for none
     */
    Duration getAccentGrowDuration() {
        return Duration.ZERO;
    }

    /**
     * Whether the panel with the keys is drawn as one cached texture
     */
    boolean shouldCachePanel() {
        return false;
    }

    /**
     * [scene px] height of the accessory strip with Done above the keys, 0 for none
     */
    double getAccessoryHeight() {
        return 0;
    }

    // [scene px] centers the icon of the key, or else places the glyph and the second text. The center of a mark is at
    // 0.3 of the key height, the same as the emoji on the comma key in Gboard (12.5 of 41.7 dp).
    private void layoutKey(Key key, Region icon, Region mark, Text glyph, Text sub, double width, double height) {
        if (key.mark() != null) {
            double w = mark.prefWidth(-1);
            double h = mark.prefHeight(w);
            mark.resizeRelocate(snapPositionX((width - w) / 2), snapPositionY(0.3 * height - h / 2), w, h);
        }
        if (icon != null) {
            double w = icon.prefWidth(-1);
            double h = icon.prefHeight(w);
            icon.resizeRelocate(snapPositionX((width - w) / 2), snapPositionY((height - h) / 2), w, h);
        } else if (key.sub() == null) {
            center(glyph, width, height / 2);
        } else {
            layoutSub(key, glyph, sub, width, height);
        }
    }

    // [scene px] centers the text horizontally in the key, with the middle of the text at the given height
    void center(Text text, double width, double y) {
        var bounds = text.getLayoutBounds();
        text.setLayoutX(snapPositionX((width - bounds.getWidth()) / 2 - bounds.getMinX()));
        text.setLayoutY(snapPositionY(y));
    }

    @Override
    public void dispose() {
        hold.stop();
        repeat.stop();
        setAccentsVisible(false);
        // the next skin already exists and owns the children and the state of the control
        removeSceneListeners();
        setOwner(null);
        stopDismissing();
        stopPresenting();
        super.dispose();
    }

    @Override
    protected double computePrefHeight(double width, double top, double right, double bottom, double left) {
        return popover ? 0 : metrics(getKeyboardType(), form).computeHeight(rows.size()) + getAccessoryStripHeight() + top + bottom;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        if (popover) {
            // a popover without an owner node keeps the position while it shrinks
            if (dismissing == null) {
                layoutPopover(x, y, width, height);
            }
            return;
        }
        double panelHeight = metrics(getKeyboardType(), form).computeHeight(rows.size());
        // on whole pixels, so the keys and the cache of the panel are on whole pixels as well
        panel.resizeRelocate(x, snapPositionY(y + height - panelHeight), width, panelHeight);
        double strip = getAccessoryStripHeight();
        if (strip > 0) {
            double size = snapSizeX(done.prefWidth(-1));
            done.resizeRelocate(snapPositionX(x + width - DONE_RIGHT - size),
                    snapPositionY(panel.getLayoutY() - strip + DONE_CENTER - size / 2), size, size);
        }
    }

    // [scene px] the height of the accessory strip, 0 without keys
    private double getAccessoryStripHeight() {
        return rows.isEmpty() ? 0 : getAccessoryHeight();
    }

    // Places the card on the side chosen in choosePopoverSide. The card is centered at the caret of the owner, but it
    // stays within the margin. The arrow is at the caret and stays within the edges of the card.
    private void layoutPopover(double x, double y, double width, double height) {
        var place = new Placement(x, y, width, height);
        double tipY = place.computeTipY(below);
        double cardY = below ? tipY + place.arrowHeight : tipY - place.arrowHeight - place.cardHeight;
        panel.resizeRelocate(snapPositionX(place.cardX), snapPositionY(cardY), place.cardWidth, place.cardHeight);
        // the base of the arrow overlaps the card by a pixel, so there is no visible seam
        arrow.resize(place.arrowWidth, place.arrowHeight);
        arrow.relocate(snapPositionX(place.arrowX - place.arrowWidth / 2),
                snapPositionY(below ? cardY - place.arrowHeight + 1 : cardY + place.cardHeight - 1));
        arrow.setRotate(below ? 0 : 180);
        grown.setPivotX(place.arrowX);
        grown.setPivotY(tipY);
        dismiss.resizeRelocate(x, y, width, height);
    }

    // Runs before the CSS pass after the owner node, the scene, or the keys changed. The card goes below the owner if
    // it fits or if there is at least as much room as above. The corner of the card at the arrow is square, as in
    // UIKit. This uses the position of the owner in the last layout and the measured sizes, so the side is already
    // known in the first pulse, before the arrow and the card have their CSS.
    private void choosePopoverSide() {
        var control = getSkinnable();
        if (!popover || aimed || dismissing != null || control == null || control.getScene() == null) {
            return;
        }
        aimed = true;
        var scene = control.getScene();
        var area = control.sceneToLocal(new BoundingBox(0, 0, scene.getWidth(), scene.getHeight()));
        var place = new Placement(area.getMinX(), area.getMinY(), area.getWidth(), area.getHeight());
        if (place.below != below) {
            below = place.below;
            control.requestLayout();
        }
        control.pseudoClassStateChanged(ABOVE, !below);
        control.pseudoClassStateChanged(CORNER_LEFT, place.arrowX - place.arrowWidth / 2 < place.cardX + CARD_RADIUS);
        control.pseudoClassStateChanged(CORNER_RIGHT,
                place.arrowX + place.arrowWidth / 2 > place.cardX + place.cardWidth - CARD_RADIUS);
    }

    // [local px] the position of the popover in the area: the bounds of the owner, the size and the left edge of the
    // card, the size and the center of the arrow, and whether the card goes below the owner
    private final class Placement {

        Placement(double x, double y, double width, double height) {
            var metrics = metrics(getKeyboardType(), form);
            cardWidth = snapSizeX(metrics.units() * metrics.maxPitch() + 2 * metrics.side());
            cardHeight = snapSizeY(metrics.computeHeight(rows.size()));
            var control = getSkinnable();
            var owner = control.getOwnerNode();
            at = owner == null || owner.getScene() == null ? new BoundingBox(x + width / 2, y, 0, 0)
                    : control.sceneToLocal(owner.getLocalToSceneTransform().transform(owner.getLayoutBounds()));
            arrowWidth = snapSizeX(ARROW_WIDTH);
            arrowHeight = snapSizeY(ARROW_HEIGHT);
            double tipX = at.getMinX() + (owner instanceof Region region ? region.snappedLeftInset() : 0) + CARET_X;
            below = at.getMaxY() - CARET_Y + arrowHeight + cardHeight <= y + height - MARGIN
                    || y + height - at.getMaxY() >= at.getMinY() - y;
            cardX = Numbers.clamp(tipX - cardWidth / 2, x + MARGIN, x + width - MARGIN - cardWidth);
            arrowX = Numbers.clamp(tipX, cardX + arrowWidth / 2, cardX + cardWidth - arrowWidth / 2);
        }

        // the tip of the arrow at the bottom or the top of the caret
        double computeTipY(boolean below) {
            return below ? at.getMaxY() - CARET_Y : at.getMinY() + CARET_Y;
        }

        private final Bounds at;
        final double cardWidth;
        final double cardHeight;
        final double arrowWidth;
        final double arrowHeight;
        final double cardX;
        final double arrowX;
        final boolean below;

    }

    // Shows a popover if the skin wants one for the keys and the form, and if there is an owner node to point at. The
    // popover shrinks away once the owner node is gone.
    private void updatePopover() {
        var control = getSkinnable();
        boolean now = control.getOwnerNode() != null && isPopover(getKeyboardType(), form);
        if (dismissing != null) {
            if (control.getOwnerNode() == null) {
                return;
            }
            // there is a new owner node while the popover shrinks
            stopDismissing();
            if (now) {
                aimed = false;
                showPopover();
                control.requestLayout();
                return;
            }
        }
        if (now == popover) {
            return;
        }
        if (!now && control.getOwnerNode() == null && Motion.isAnimated(control)) {
            dismissPopover();
            return;
        }
        setPopover(now);
    }

    private void setPopover(boolean now) {
        popover = now;
        aimed = false;
        var control = getSkinnable();
        control.setPopoverShowing(now);
        control.pseudoClassStateChanged(POPOVER, now);
        updatePartVisibility();
        // caches the shadow and the squared corner of the card, so they are drawn only once. The press layer is above
        // them.
        frame.setCache(now);
        if (now) {
            showPopover();
        } else {
            stopPresenting();
        }
        control.requestLayout();
    }

    // Scales the popover up from the tip of the arrow and fades it in. With reduced motion, it only fades in.
    // unmeasured: the curve. The ~1.5 % overshoot of the other iPad popovers is left out.
    private void showPopover() {
        stopPresenting();
        var control = getSkinnable();
        if (!popover || dismissing != null || !Motion.isAnimated(control)) {
            return;
        }
        double from = Motion.isReduced(control) ? 1 : 0;
        presenting = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(frame.opacityProperty(), 0),
                        new KeyValue(grown.xProperty(), from), new KeyValue(grown.yProperty(), from)),
                new KeyFrame(PRESENT, new KeyValue(frame.opacityProperty(), 1, EASE_IN_OUT),
                        new KeyValue(grown.xProperty(), 1, EASE_IN_OUT), new KeyValue(grown.yProperty(), 1, EASE_IN_OUT)));
        presenting.setOnFinished(event -> {
            presenting = null;
            frame.setCacheHint(CacheHint.DEFAULT);
        });
        // scales the cached card and shadow while the popover grows, instead of drawing them again for each frame
        frame.setCacheHint(CacheHint.SCALE);
        presenting.play();
    }

    // Shrinks the popover into the tip of the arrow and fades it out. With reduced motion, it only fades out. The keys
    // take no more touches, and touches outside of the popover go to the app. At the end, the keyboard is no longer a
    // popover and opens on the first page again.
    // unmeasured: the curve, the same as in present
    private void dismissPopover() {
        var control = getSkinnable();
        hold.stop();
        repeat.stop();
        setAccentsVisible(false);
        showPressedKey(null);
        if (presenting != null) {
            presenting.stop();
            presenting = null;
        }
        double to = Motion.isReduced(control) ? 1 : 0;
        dismissing = new Timeline(new KeyFrame(PRESENT, new KeyValue(frame.opacityProperty(), 0, EASE_IN_OUT),
                new KeyValue(grown.xProperty(), to, EASE_IN_OUT), new KeyValue(grown.yProperty(), to, EASE_IN_OUT)));
        dismissing.setOnFinished(event -> {
            stopDismissing();
            setPopover(false);
            openFirstPage();
        });
        frame.setMouseTransparent(true);
        frame.setCacheHint(CacheHint.SCALE);
        updatePartVisibility();
        dismissing.play();
    }

    private void stopDismissing() {
        if (dismissing != null) {
            dismissing.stop();
            dismissing = null;
        }
        frame.setMouseTransparent(false);
        updatePartVisibility();
    }

    private void stopPresenting() {
        if (presenting != null) {
            presenting.stop();
            presenting = null;
        }
        frame.setCacheHint(CacheHint.DEFAULT);
        frame.setOpacity(1);
        grown.setX(1);
        grown.setY(1);
    }

    FormFactor getFormFactor() {
        return form;
    }

    KeyboardType getKeyboardType() {
        var keys = getSkinnable().getKeyboardType();
        return keys != null ? keys : KeyboardType.NONE;
    }

    Locale getEffectiveLocale() {
        var locale = getSkinnable().getLocale();
        return locale != null ? locale : Locale.getDefault();
    }

    // whether the globe key shows, which requires at least two languages
    boolean hasGlobeKey() {
        return getSkinnable().getLocales().size() > 1;
    }

    // the three letter rows of the locale on this platform, each key one unit wide
    List<List<Key>> createLetterRows() {
        return createLetterRows(getLetterLayout(getEffectiveLocale()), getExtraLetters(getEffectiveLocale()));
    }

    // the LatinIME list for the letter in the current locale, loaded once per language
    List<String> getLatinAccents(String letter) {
        if (!getEffectiveLocale().getLanguage().equals(listsLanguage)) {
            listsLanguage = getEffectiveLocale().getLanguage();
            lists = loadLatinAccents(getEffectiveLocale());
        }
        return lists.getOrDefault(letter, List.of());
    }

    // [LatinIME] java/res/xml/key_styles_currency.xml: the currency on the number page. This is € in the euro
    // countries, and for a language without a region if its country has the euro. Differences in Gboard: ₺ for Turkish,
    // and $ for Swedish and Danish without a region, where LatinIME has the euro. In total Gboard has € for fr, es, and
    // de-AT, $ for sv, de-CH, and en, and ₺ for tr.
    // unverified: iOS other than German
    String getCurrency() {
        var locale = getEffectiveLocale();
        if (getLanguage(locale).equals("tr")) {
            return "₺";
        }
        return switch (locale.getCountry()) {
            case "AD", "AT", "BE", "CY", "EE", "FI", "FR", "DE", "GR", "IE", "IT", "XK", "LU", "MT", "MC", "ME", "NL",
                 "PT", "SM", "SK", "SI", "ES", "VA" -> "€";
            case "" -> switch (getLanguage(locale)) {
                case "de", "es", "el", "fi", "fr", "it", "nl", "sk", "sl", "ca", "et", "lb", "mt" -> "€";
                default -> "$";
            };
            default -> "$";
        };
    }

    // the nodes of the keys on the page, in the order of the rows
    List<KeyNode> getKeyNodes() {
        return nodes;
    }

    private void rebuild() {
        aimed = false;
        pageTouch = null;
        fingers.clear();
        pressing = -1;
        hold.stop();
        repeat.stop();
        setAccentsVisible(false);
        showPressedKey(null);
        rows = rows(getKeyboardType(), page, form);
        under = rows.isEmpty() ? null : getKeyBelowRows(getKeyboardType(), form);
        nodes.clear();
        for (var row : rows) {
            for (var key : row) {
                if (key.kind() != Kind.GAP) {
                    nodes.add(new KeyNode(key));
                }
            }
        }
        if (under != null) {
            nodes.add(new KeyNode(under.key()));
        }
        updateShift();
        panel.getNodes().setAll(nodes);
        // When the skin changes, Control keeps the nodes of the old skin. This replaces them.
        getChildren().setAll(dismiss, frame, press, fade, callout, accents, done);
        updatePopover();
        updatePartVisibility();
        getSkinnable().requestLayout();
    }

    // updates which parts show for the rows, the accessory, and the popover. This must happen outside of the layout.
    private void updatePartVisibility() {
        dismiss.setVisible(popover && dismissing == null);
        arrow.setVisible(popover);
        panel.setVisible(popover || metrics(getKeyboardType(), form).computeHeight(rows.size()) > 0);
        done.setVisible(!popover && getAccessoryStripHeight() > 0);
    }

    // a new field opens on the first page, the same as every time the keyboard opens on both platforms
    private void openFirstPage() {
        if (page != firstPage(getKeyboardType())) {
            page = firstPage(getKeyboardType());
            rebuild();
        }
    }

    private void updateShift() {
        boolean shifted = getSkinnable().isShifted();
        for (var node : nodes) {
            node.showShift(shifted, getSkinnable().isCapsLock());
        }
    }

    // A popover shows again every time it is added to a scene. Leaving a scene releases the held key.
    private void setScene(Scene scene) {
        removeSceneListeners();
        followed = scene;
        if (scene != null) {
            scene.widthProperty().addListener(sceneSize);
            scene.heightProperty().addListener(sceneSize);
        }
        updateForm();
        if (scene != null) {
            showPopover();
        } else {
            fingers.clear();
            pressing = -1;
            hold.stop();
            repeat.stop();
            showPressedKey(null);
            stopPresenting();
        }
    }

    private void removeSceneListeners() {
        if (followed != null) {
            followed.widthProperty().removeListener(sceneSize);
            followed.heightProperty().removeListener(sceneSize);
            followed = null;
        }
    }

    // keeps the popover at the owner node while the node moves, such as in a scroll or a layout of the root
    private void setOwner(Node owner) {
        if (followedOwner != null) {
            followedOwner.localToSceneTransformProperty().removeListener(ownerMoved);
            followedOwner.layoutBoundsProperty().removeListener(ownerMoved);
        }
        followedOwner = owner;
        if (owner != null) {
            owner.localToSceneTransformProperty().addListener(ownerMoved);
            owner.layoutBoundsProperty().addListener(ownerMoved);
        }
    }

    private void updateForm() {
        double width = followed != null ? followed.getWidth() : 0;
        double height = followed != null ? followed.getHeight() : 0;
        var now = Math.min(width, height) >= TABLET_SIDE
                ? width > height ? FormFactor.TABLET_LANDSCAPE : FormFactor.TABLET
                : width > height ? FormFactor.PHONE_LANDSCAPE : FormFactor.PHONE;
        if (now != form) {
            form = now;
            getSkinnable().pseudoClassStateChanged(LANDSCAPE, now.isLandscape());
            getSkinnable().pseudoClassStateChanged(TABLET, now.isTablet());
            rebuild();
        }
    }

    private void runKey(Key key, int clickCount) {
        if (chose) {
            return;
        }
        var control = getSkinnable();
        switch (key.kind()) {
            case LETTER -> control.type(key.text(), true);
            case TEXT -> control.type(key.text());
            case SPACE -> control.type(" ");
            case SHIFT -> control.updateShift(clickCount);
            case ENTER -> control.fireReturn();
            case GLOBE -> control.selectNextLocale();
            // delete already ran when the key was touched
            case DELETE, PAGE, INERT, GAP -> {
            }
        }
    }

    // Both platforms switch pages as soon as the page key is touched. The key of the new page under the finger is held
    // until the release. This release types nothing. All other keys are held directly.
    //
    // The page key stays in the panel, hidden, until the next rows. The scene sends the click to the deepest node that
    // contains both the pressed and the released target. If the page key were removed, this would be the scene itself,
    // and the keyboard on the desktop would treat it as a tap outside of the keys.
    private void startPress(KeyNode key, double sceneX, double sceneY) {
        if (key.getKey().kind() == Kind.PAGE) {
            page = key.getKey().page();
            rebuild();
            key.setVisible(false);
            panel.getNodes().add(key);
            pageTouch = new Point2D(sceneX, sceneY);
        } else {
            showPressedKey(key);
            chose = false;
            if (key.getKey().kind() == Kind.DELETE) {
                startDeleting();
            } else if (key.getKey().kind() == Kind.LETTER && !accents(key.getKey()).isEmpty()) {
                hold.start(Duration.seconds(accentHold()));
            }
        }
    }

    // Gboard: the first delete is at the touch, the next one after the delay, and then one for each interval. The
    // release or new rows end the press and the repeats.
    // unmeasured: whether the iPhone deletes at the touch
    private void startDeleting() {
        getSkinnable().fireDelete();
        if (press.isVisible()) {
            repeat.start(Duration.seconds(getDeleteRepeatDelay()));
        }
    }

    private void repeatDelete() {
        getSkinnable().fireDelete();
        if (press.isVisible()) {
            repeat.start(Duration.seconds(getDeleteRepeatInterval()));
        }
    }

    // Shows the long-press list of the held key above the row instead of the callout. The list stays inside of the
    // keyboard. The held letter is highlighted, or the first entry if the list does not contain the letter.
    private void openAccents() {
        var key = press.node;
        var entries = accents(key.getKey());
        var metrics = accentMetrics();
        int count = entries.size();
        double width = getSkinnable().getWidth();
        double center = panel.getLayoutX() + key.getLayoutX() + key.getWidth() / 2;
        int start = Math.max(0, entries.indexOf(key.getKey().text()));
        double[] columns = new double[count];
        int[] rowOf = new int[count];
        int rowCount;
        int columnCount;
        int left;
        if (metrics.oneRow()) {
            rowCount = (count + metrics.columns() - 1) / metrics.columns();
            columnCount = (count + rowCount - 1) / rowCount;
            left = start % columnCount;
            for (int i = 0; i < count; i++) {
                rowOf[i] = i / columnCount;
                columns[i] = i % columnCount;
            }
            if (columnCount * metrics.cellWidth() + 2 * metrics.padX() > width) {
                metrics = new AccentMetrics((width - 2 * metrics.padX()) / columnCount, metrics.cellHeight(),
                        metrics.padX(), metrics.padY(), metrics.above(), metrics.columns(), true);
            }
        } else {
            // [LatinIME] MoreKeysKeyboard.MoreKeysKeyboardParams: setParameters, getOptimizedColumns, and
            // getAutomaticColumnPos. Gboard counts the padding of the card and half a cell as used on each side, and
            // leaves a short top row unshifted (sv and de-AT o, tr s).
            int most = metrics.columns();
            rowCount = (count + most - 1) / most;
            columnCount = Math.min(count, most);
            while (count % columnCount != 0 && columnCount - count % columnCount >= rowCount) {
                columnCount--;
            }
            double used = metrics.padX() + metrics.cellWidth() / 2;
            int leftRoom = Math.max(0, (int) Math.floor((center - used) / metrics.cellWidth()));
            int rightRoom = Math.max(0, (int) Math.floor((width - center - used) / metrics.cellWidth()));
            left = (columnCount - 1) / 2;
            int right = columnCount - left;
            if (left > leftRoom) {
                left = leftRoom;
                right = columnCount - left;
            } else if (right > rightRoom + 1) {
                right = rightRoom + 1;
                left = columnCount - right;
            }
            for (int i = 0; i < count; i++) {
                rowOf[i] = i / columnCount;
                columns[i] = left + computeLatinColumn(i % columnCount, left, right);
            }
        }
        double listWidth = columnCount * metrics.cellWidth() + 2 * metrics.padX();
        double listHeight = rowCount * metrics.cellHeight() + 2 * metrics.padY();
        double x = Math.max(0, Math.min(center - (left + 0.5) * metrics.cellWidth() - metrics.padX(), width - listWidth));
        double y = panel.getLayoutY() + key.getLayoutY() - metrics.above() - listHeight;
        accents.show(entries, columns, rowOf, rowCount, metrics, getSkinnable().isShifted() ? getEffectiveLocale() : null);
        accents.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(listWidth), snapSizeY(listHeight));
        accents.highlight(start);
        accentsGrown.setPivotX(listWidth / 2);
        accentsGrown.setPivotY(listHeight);
        keyBottom = panel.getLayoutY() + key.getLayoutY() + key.getHeight();
        fade.resizeRelocate(panel.getLayoutX(), panel.getLayoutY(), panel.getWidth(), panel.getHeight());
        setAccentsVisible(true);
        growAccents();
    }

    // With reduced motion the list does not grow.
    // unmeasured: the curve and the start. The card in Gboard has ~0.4 of the size in the first frame, scaled from the
    // bottom.
    private void growAccents() {
        var control = getSkinnable();
        if (getAccentGrowDuration().greaterThan(Duration.ZERO) && Motion.isAnimated(control) && !Motion.isReduced(control)) {
            growing = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(accentsGrown.xProperty(), GROW_FROM),
                            new KeyValue(accentsGrown.yProperty(), GROW_FROM)),
                    new KeyFrame(getAccentGrowDuration(), new KeyValue(accentsGrown.xProperty(), 1, Interpolator.EASE_OUT),
                            new KeyValue(accentsGrown.yProperty(), 1, Interpolator.EASE_OUT)));
            // already set for the first frame, before the first pulse of the timeline
            accentsGrown.setX(GROW_FROM);
            accentsGrown.setY(GROW_FROM);
            growing.play();
        }
    }

    // [LatinIME] getAutomaticColumnPos: the column of the n-th entry of a row, relative to the first entry. The entries
    // go right and left of the first entry in turn, as long as there is room on that side.
    private static int computeLatinColumn(int n, int left, int right) {
        int column = 0;
        int toRight = 1;
        int toLeft = 0;
        for (int i = 0; i < n; ) {
            if (toRight < right) {
                column = toRight++;
                i++;
            }
            if (i < n && toLeft < left) {
                column = -++toLeft;
                i++;
            }
        }
        return column;
    }

    private void setAccentsVisible(boolean show) {
        if (growing != null) {
            growing.stop();
            growing = null;
        }
        accentsGrown.setX(1);
        accentsGrown.setY(1);
        accents.setVisible(show);
        fade.setVisible(show && fadesKeys());
        if (show) {
            callout.setVisible(false);
        }
    }

    // Highlights the entry under the finger, or none outside of the list. The held key below the list still counts as
    // inside.
    private void highlightEntryAt(double sceneX, double sceneY) {
        if (accents.isVisible()) {
            var at = getSkinnable().sceneToLocal(sceneX, sceneY);
            var in = accents.sceneToLocal(sceneX, sceneY);
            double x = in.getX();
            double y = in.getY();
            boolean inside = x >= 0 && x <= accents.getWidth() && y >= 0 && at.getY() <= keyBottom;
            accents.highlight(inside ? accents.findEntryAt(x, y) : -1);
        }
    }

    // types the highlighted entry if the list shows, and hides the layers
    private void release() {
        pageTouch = null;
        hold.stop();
        repeat.stop();
        if (accents.isVisible()) {
            chose = true;
            String entry = accents.getHighlightedEntry();
            setAccentsVisible(false);
            if (entry != null) {
                getSkinnable().type(entry);
            }
        }
        showPressedKey(null);
    }

    // Handles the press of a finger. Any other held key except for shift is released first, because in fast typing the
    // next key is touched before the last one is released, on both platforms. A second touch on shift within the time
    // of a double tap turns on caps lock.
    // unmeasured: the rollover and the double tap time of shift on both platforms
    private void onTouchPressed(KeyNode node, TouchPoint point) {
        touched = true;
        liftHeldKeys();
        if (node.getKey().kind() == Kind.LETTER && holdsShift()) {
            chorded = true;
            getSkinnable().setShifted(true);
        }
        if (node.getKey().kind() == Kind.SHIFT) {
            chorded = false;
            long now = ControlClock.nanos();
            shiftClicks = shiftTouched != Long.MIN_VALUE
                    && now - shiftTouched <= Math.round(Gestures.DOUBLE_TAP.toMillis() * 1_000_000) ? 2 : 1;
            shiftTouched = now;
        } else {
            shiftTouched = Long.MIN_VALUE;
        }
        startPress(node, point.getSceneX(), point.getSceneY());
        fingers.put(point.getId(), new Finger(node, point.getSceneX(), point.getSceneY()));
        pressing = point.getId();
    }

    private void onTouchMoved(KeyNode node, TouchPoint point) {
        var finger = fingers.get(point.getId());
        if (finger != null && finger.node() == node) {
            fingers.put(point.getId(), new Finger(node, point.getSceneX(), point.getSceneY()));
            if (pressing == point.getId()) {
                highlightEntryAt(point.getSceneX(), point.getSceneY());
            }
        }
    }

    // If a letter was touched while shift was held, the release turns shift off. Otherwise the release toggles shift
    // like a tap.
    // unmeasured: the combination on both platforms, and typing the held letter when shift is released, so that a shift
    // that is released first still capitalizes the letter
    private void onTouchReleased(KeyNode node, TouchPoint point) {
        var finger = fingers.get(point.getId());
        if (finger != null && finger.node() == node) {
            fingers.remove(point.getId());
            if (node.getKey().kind() == Kind.SHIFT && chorded) {
                liftHeldKeys();
                chorded = false;
                getSkinnable().setShifted(false);
            } else {
                releaseFinger(point.getId(), new Finger(node, point.getSceneX(), point.getSceneY()),
                        node.getKey().kind() == Kind.SHIFT ? shiftClicks : 1);
            }
        }
    }

    // releases the keys under all fingers except for a held shift
    private void liftHeldKeys() {
        for (var id : List.copyOf(fingers.keySet())) {
            var finger = fingers.get(id);
            if (finger != null && finger.node().getKey().kind() != Kind.SHIFT) {
                fingers.remove(id);
                releaseFinger(id, finger, 1);
            }
        }
    }

    // Releases the finger and clicks the key if the finger is still on it. Letters are capitals while shift is held.
    private void releaseFinger(int id, Finger finger, int clickCount) {
        if (pressing == id) {
            pressing = -1;
            release();
        }
        var node = finger.node();
        if (node.getLayoutBounds().contains(node.sceneToLocal(finger.sceneX(), finger.sceneY()))) {
            runKey(node.getKey(), clickCount);
        }
        if (node.getKey().kind() == Kind.LETTER && chorded && holdsShift()) {
            getSkinnable().setShifted(true);
        }
    }

    private boolean holdsShift() {
        return fingers.values().stream().anyMatch(finger -> finger.node().getKey().kind() == Kind.SHIFT);
    }

    // whether the mouse event was synthesized from a touch. The touch has already been handled
    private boolean isFromTouch(MouseEvent event) {
        return touched && event.isSynthesized();
    }

    // shows the pressed look over the held key and the callout above it, or hides both for null
    private void showPressedKey(KeyNode key) {
        boolean calls = key != null && key.typesSingleCharacter();
        if (key != null) {
            double keyX = panel.getLayoutX() + key.getLayoutX();
            double keyY = panel.getLayoutY() + key.getLayoutY();
            press.getStyleClass().setAll("press");
            press.getStyleClass().addAll(key.getStyleClass().subList(1, key.getStyleClass().size()));
            if (calls) {
                press.getStyleClass().add("called");
                if (key.getKey().kind() == Kind.TEXT) {
                    press.getStyleClass().add("character");
                }
            }
            press.show(key);
            press.node = key;
            press.resizeRelocate(keyX, keyY, key.getWidth(), key.getHeight());
            if (calls) {
                callout.glyph.setText(key.glyph.getText());
                double width = snapSizeX(callout.prefWidth(-1));
                double height = snapSizeY(callout.prefHeight(width));
                callout.resizeRelocate(snapPositionX(keyX + (key.getWidth() - width) / 2), snapPositionY(keyY - height),
                        width, height);
            }
        }
        press.setVisible(key != null);
        callout.setVisible(calls);
    }

    /**
     * The character of the held key, shown above the key
     */
    private static final class Callout extends Region {

        Callout() {
            glyph.getStyleClass().add("glyph");
            glyph.setTextOrigin(VPos.CENTER);
            getChildren().add(glyph);
        }

        @Override
        protected void layoutChildren() {
            var bounds = glyph.getLayoutBounds();
            glyph.setLayoutX(snapPositionX((getWidth() - bounds.getWidth()) / 2 - bounds.getMinX()));
            glyph.setLayoutY(snapPositionY(getHeight() / 2));
        }

        private final Text glyph = new Text();

    }

    /**
     * The long-press list with a cell for each entry. The highlighted entry has the pseudo-class selected.
     */
    private static final class Accents extends Region {

        // shows the entries in the shifted case of the locale, or in lower case for null
        void show(List<String> entries, double[] columns, int[] rows, int rowCount, AccentMetrics metrics,
                  Locale shifted) {
            this.entries = entries;
            this.columns = columns;
            this.rows = rows;
            this.rowCount = rowCount;
            this.metrics = metrics;
            var cells = new ArrayList<Node>();
            for (var entry : entries) {
                var glyph = new Text(shifted != null && entry.codePointCount(0, entry.length()) == 1
                        ? OnScreenKeyboard.toUpperCase(entry, shifted) : entry);
                glyph.getStyleClass().add("glyph");
                var cell = new StackPane(glyph);
                cell.getStyleClass().add("accent");
                cells.add(cell);
            }
            getChildren().setAll(cells);
            highlighted = -1;
        }

        // [px] from the top left corner of the list. Returns the nearest entry in the row at the given height.
        int findEntryAt(double x, double y) {
            int row = rowCount - 1 - (int) Math.floor((y - metrics.padY()) / metrics.cellHeight());
            row = Math.max(0, Math.min(rowCount - 1, row));
            int nearest = -1;
            for (int i = 0; i < entries.size(); i++) {
                if (rows[i] == row && (nearest < 0 || Math.abs(computeCenterX(i) - x) < Math.abs(computeCenterX(nearest) - x))) {
                    nearest = i;
                }
            }
            return nearest;
        }

        // the index of the entry, or -1 for none
        void highlight(int index) {
            highlighted = index;
            for (int i = 0; i < getChildren().size(); i++) {
                getChildren().get(i).pseudoClassStateChanged(SELECTED, i == index);
            }
        }

        String getHighlightedEntry() {
            return highlighted < 0 ? null : entries.get(highlighted);
        }

        private double computeCenterX(int i) {
            return metrics.padX() + (columns[i] + 0.5) * metrics.cellWidth();
        }

        @Override
        protected void layoutChildren() {
            for (int i = 0; i < entries.size(); i++) {
                double y = metrics.padY() + (rowCount - 1 - rows[i]) * metrics.cellHeight();
                getChildren().get(i).resizeRelocate(snapPositionX(computeCenterX(i) - metrics.cellWidth() / 2),
                        snapPositionY(y), snapSizeX(metrics.cellWidth()), snapSizeY(metrics.cellHeight()));
            }
        }

        private List<String> entries = List.of();
        private double[] columns;
        private int[] rows;
        private int rowCount;
        private AccentMetrics metrics;
        private int highlighted = -1;

    }

    /**
     * The held key drawn again, with the fill and the glyph, icon, or text with a second text. The nodes are reused for
     * the next held key.
     */
    private final class PressedKey extends Region {

        PressedKey() {
            glyph.getStyleClass().add("glyph");
            glyph.setTextOrigin(VPos.CENTER);
            sub.getStyleClass().add("sub");
            sub.setTextOrigin(VPos.CENTER);
            getChildren().addAll(glyph, sub, icon, mark);
        }

        void show(KeyNode node) {
            held = node.getKey();
            showsIcon = node.icon != null;
            glyph.setVisible(!showsIcon);
            glyph.setText(showsIcon ? null : node.glyph.getText());
            sub.setVisible(held.sub() != null);
            sub.setText(held.sub());
            icon.setVisible(showsIcon);
            if (showsIcon) {
                icon.getStyleClass().setAll("symbol", node.getLabel());
            }
            mark.setVisible(held.mark() != null);
            if (held.mark() != null) {
                mark.getStyleClass().setAll("symbol", held.mark(), "mark");
            }
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            if (held != null) {
                layoutKey(held, showsIcon ? icon : null, mark, glyph, sub, getWidth(), getHeight());
            }
        }

        private final Text glyph = new Text();
        private final Text sub = new Text();
        private final Region icon = new Region();
        private final Region mark = new Region();
        private KeyNode node;
        private Key held;
        private boolean showsIcon;

    }

    /**
     * The keys in rows on the fill of the panel
     */
    private final class Panel extends Region {

        ObservableList<Node> getNodes() {
            return getChildren();
        }

        @Override
        protected void layoutChildren() {
            var metrics = metrics(getKeyboardType(), form);
            double width = getWidth();
            double pitch = metrics.computePitch(width);
            double rowY = metrics.top();
            int index = 0;
            for (var row : rows) {
                double units = row.stream().mapToDouble(Key::units).sum();
                double keyX = (width - units * pitch) / 2;
                for (var key : row) {
                    double keyWidth = key.units() * pitch;
                    if (key.kind() != Kind.GAP) {
                        // the style class can set a larger min height, which makes the key taller but keeps the top of
                        // the row
                        var node = nodes.get(index++);
                        node.resizeRelocate(snapPositionX(keyX + metrics.gap() / 2), snapPositionY(rowY),
                                snapSizeX(keyWidth - metrics.gap()),
                                snapSizeY(Math.max(metrics.keyHeight(), node.getMinHeight())));
                    }
                    keyX += keyWidth;
                }
                rowY += metrics.keyHeight() + metrics.rowGap();
            }
            if (under != null) {
                double size = under.size();
                double y = rowY - metrics.rowGap() + under.centerY();
                nodes.get(index).resizeRelocate(snapPositionX(under.centerX() - size / 2), snapPositionY(y - size / 2),
                        snapSizeX(size), snapSizeY(size));
            }
            if (pageTouch != null) {
                var at = sceneToLocal(pageTouch);
                pageTouch = null;
                showPressedKey(nodes.stream()
                        .filter(node -> at.getX() >= node.getLayoutX() && at.getX() < node.getLayoutX() + node.getWidth()
                                && at.getY() >= node.getLayoutY() && at.getY() < node.getLayoutY() + node.getHeight())
                        .findFirst().orElse(null));
            }
        }

    }

    /**
     * The fill of a key with a glyph, an icon, or a text and an optional second text
     */
    final class KeyNode extends Region {

        KeyNode(Key key) {
            this.key = key;
            getStyleClass().add("key");
            getStyleClass().addAll(key.look().split(" "));
            switch (key.kind()) {
                case SHIFT, DELETE, GLOBE -> addIcon(key.kind().name().toLowerCase());
                case INERT -> addIcon(key.text());
                case ENTER -> {
                    getStyleClass().add("return-" + getSkinnable().getReturnKey().name().toLowerCase());
                    addIcon(getReturnIcon(getSkinnable().getReturnKey()));
                }
                case SPACE -> {
                    if (key.text() == null) {
                        addIcon("space");
                    } else {
                        addGlyph();
                    }
                }
                default -> addGlyph();
            }
            if (key.sub() != null) {
                sub.getStyleClass().add("sub");
                sub.setTextOrigin(VPos.CENTER);
                sub.setText(key.sub());
                getChildren().add(sub);
            }
            if (key.mark() != null) {
                mark.getStyleClass().addAll("symbol", key.mark(), "mark");
                getChildren().add(mark);
            }
            setOnMouseClicked(event -> {
                if (!isFromTouch(event)) {
                    runKey(key, event.getClickCount());
                }
            });
            setOnMousePressed(event -> {
                if (!isFromTouch(event)) {
                    startPress(this, event.getSceneX(), event.getSceneY());
                }
            });
            // the drags of a press stay with the pressed key, also over the list above it, the same as for touches
            setOnMouseDragged(event -> {
                if (!isFromTouch(event)) {
                    highlightEntryAt(event.getSceneX(), event.getSceneY());
                }
            });
            setOnMouseReleased(event -> {
                if (!isFromTouch(event)) {
                    release();
                }
            });
            setOnTouchPressed(event -> onTouchPressed(this, event.getTouchPoint()));
            setOnTouchMoved(event -> onTouchMoved(this, event.getTouchPoint()));
            setOnTouchReleased(event -> onTouchReleased(this, event.getTouchPoint()));
        }

        Key getKey() {
            return key;
        }

        // whether the key types a single character and is not on a pad
        boolean typesSingleCharacter() {
            return (key.kind() == Kind.LETTER || key.kind() == Kind.TEXT) && !getStyleClass().contains("pad")
                    && key.text().codePointCount(0, key.text().length()) == 1;
        }

        // the text of the glyph, or the style class of the icon
        String getLabel() {
            return icon != null ? icon.getStyleClass().get(1) : glyph.getText();
        }

        private void addGlyph() {
            glyph.getStyleClass().add("glyph");
            glyph.setTextOrigin(VPos.CENTER);
            getChildren().add(glyph);
        }

        private void addIcon(String name) {
            icon = new Region();
            icon.getStyleClass().addAll("symbol", name);
            getChildren().add(icon);
        }

        void showShift(boolean shifted, boolean capsLock) {
            if (key.kind() == Kind.SHIFT) {
                icon.getStyleClass().set(1, capsLock ? "caps-lock" : shifted ? "shift-on" : "shift");
            } else if (key.kind() == Kind.LETTER) {
                glyph.setText(shifted ? OnScreenKeyboard.toUpperCase(key.text(), getEffectiveLocale()) : key.text());
            } else if (icon == null) {
                glyph.setText(key.text());
            }
        }

        @Override
        protected void layoutChildren() {
            layoutKey(key, icon, mark, glyph, sub, getWidth(), getHeight());
        }

        private final Key key;
        private final Text glyph = new Text();
        private final Text sub = new Text();
        private final Region mark = new Region();
        private Region icon;

    }

    private final Panel panel = new Panel();
    // the arrow of the popover, which points up, and the frame that gives the arrow and the card one shadow
    private final Region arrow = new Region();
    private final Group frame = new Group(arrow, panel);
    // scales the frame about the tip of the arrow while the popover shows or hides
    private final Scale grown = new Scale();
    // covers the area around the popover, similar to PopoverDismissRegion in UIKit
    private final Region dismiss = Scrims.createWithDismissButton(() -> getSkinnable().fireDone());
    private final PressedKey press = new PressedKey();
    // same scale as the frame, for the press layer. The layer is not inside of the frame because of the cache.
    private final Scale pressGrown = new Scale();
    private final Callout callout = new Callout();
    private final Region fade = new Region();
    private final Accents accents = new Accents();
    // scales the long-press list about the center of the bottom while it grows
    private final Scale accentsGrown = new Scale();
    private final Delay hold = new Delay(this::openAccents);
    private final Delay repeat = new Delay(this::repeatDelete);
    private final StackPane done = new StackPane();
    private final List<KeyNode> nodes = new ArrayList<>();
    private final InvalidationListener sceneSize = obs -> {
        aimed = false;
        updateForm();
    };
    private final InvalidationListener ownerMoved = obs -> {
        aimed = false;
        getSkinnable().requestLayout();
    };
    private List<List<Key>> rows = List.of();
    private KeyBelowRows under;
    private KeyPage page;
    private Scene followed;
    private Node followedOwner;
    private FormFactor form = FormFactor.PHONE;
    private boolean popover;
    // whether the popover is below the owner, and whether this side was chosen since the last change of the owner or
    // keys
    private boolean below = true;
    private boolean aimed;
    // the show and hide animations of the popover, also used by the tests
    Animation presenting;
    Animation dismissing;
    // the grow animation of the long-press list
    private Animation growing;
    private String listsLanguage;
    private Map<String, List<String>> lists;
    // [scene px] the bottom of the held key, where the area of the list ends
    private double keyBottom;
    // whether the release used the long-press list, so the click that follows types nothing
    private boolean chose;
    // [scene px] where a page key was touched. The next layout of the panel holds the key of the new page at this
    // point.
    private Point2D pageTouch;
    // The fingers on keys by the ID of the touch point, and the finger of the held key, or -1 for none. Once a touch
    // has arrived, the mouse events of the touch screen are ignored.
    private final Map<Integer, Finger> fingers = new HashMap<>();
    private int pressing = -1;
    private boolean touched;
    // [ns] the time of the last touch on shift, and the click count of the current touch on shift
    private long shiftTouched = Long.MIN_VALUE;
    private int shiftClicks = 1;
    // whether a letter was touched while shift was held
    private boolean chorded;

    // [scene px] the last position of the finger
    private record Finger(KeyNode node, double sceneX, double sceneY) {
    }

    // [pt] measured on the iPhone, the only skin with the strip: the distance of Done from the right edge of the
    // keyboard, and the center of Done below the top of the strip
    private static final double DONE_RIGHT = 15.7;
    private static final double DONE_CENTER = 23.7;
    private static final double TABLET_SIDE = 600;
    // [pt] measured for the number pad on the iPad 11" at 2x: the tip of the arrow is 1.25 right of the text start in
    // the field (the inner edge of the padding here) and ~6.5 above the bottom of the field, and the card is 10 from
    // the edge of the screen
    private static final double CARET_X = 1.25;
    private static final double CARET_Y = 6.5;
    private static final double MARGIN = 10;
    // [pt] the arrow is 33 x 13.5 with the shape from the scss, and the corners of the card are ~34 as in the scss. The
    // arrow can square one of the corners.
    private static final double ARROW_WIDTH = 33;
    private static final double ARROW_HEIGHT = 13.5;
    private static final double CARD_RADIUS = 34;
    // [s] measured on the iPad: the popover shows in ~0.2 and hides in ~0.2 to 0.25
    private static final Duration PRESENT = Duration.seconds(0.2);
    private static final double GROW_FROM = 0.4;
    private static final Interpolator EASE_IN_OUT = Interpolator.SPLINE(0.42, 0, 0.58, 1);
    private static final PseudoClass LANDSCAPE = PseudoClass.getPseudoClass("landscape");
    private static final PseudoClass TABLET = PseudoClass.getPseudoClass("tablet");
    private static final PseudoClass POPOVER = PseudoClass.getPseudoClass("popover");
    private static final PseudoClass ABOVE = PseudoClass.getPseudoClass("above");
    private static final PseudoClass CORNER_LEFT = PseudoClass.getPseudoClass("corner-left");
    private static final PseudoClass CORNER_RIGHT = PseudoClass.getPseudoClass("corner-right");
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
