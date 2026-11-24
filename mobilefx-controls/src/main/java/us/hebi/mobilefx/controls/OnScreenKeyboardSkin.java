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
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.SkinBase;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.Keys;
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
 * The keys of an {@link OnScreenKeyboard} in rows on a panel at its bottom, from the layout a skin gives for its keys,
 * page and orientation, at the metrics the skin measured for that layout. The panel takes the touches between the keys,
 * the control none above it. A key types on a click, so a press that slides off it types nothing; a page key shows its
 * page at the touch. A held key shows in a layer above the panel: the key drawn again in its pressed fill over it and,
 * for a key that types one character, the callout with that character above it, shared nodes moved to the key, so a
 * skin may draw the panel as one cached texture, which the keyboard's slide only moves and a press leaves as it is.
 * A letter held with a long-press list shows the list in place of the callout, a drag moves its highlight and the
 * release types the highlighted entry, nothing outside it.
 * iOS's accessory adds a strip over the keys with Done in it. A layout that a skin shows as a popover goes on a card
 * with an arrow at the control's anchor, the card its rows' height and its widest pitch, and a tap outside it calls
 * onDone.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
@Reachable(resources = "keyboard-*.properties")
abstract class OnScreenKeyboardSkin extends SkinBase<OnScreenKeyboard> {

    /**
     * The pages of a layout: its letters or pad, the digits and punctuation, and further symbols
     */
    enum Page {LETTERS, NUMBERS, SYMBOLS}

    enum Kind {LETTER, TEXT, SPACE, SHIFT, DELETE, ENTER, PAGE, GLOBE, INERT, GAP}

    /**
     * LatinIME's letter layouts: German's y and z swapped, French's AZERTY, the Nordic languages' extra key on row 1 and
     * two on row 2, Spanish's one on row 2, and Swiss's QWERTZ with the extra keys of the Nordic ones
     */
    enum Family {QWERTY, QWERTZ, AZERTY, NORDIC, SPANISH, SWISS}

    /**
     * A key of a row, units of the layout's pitch wide, with the style class of its look. A letter types its text in the
     * shift's case, text and space type theirs, a page key shows its page, a gap is room without a key
     */
    record Key(Kind kind, String text, String sub, Page page, double units, String look) {

        Key wide(double units) {
            return new Key(kind, text, sub, page, units, look);
        }

        Key look(String look) {
            return new Key(kind, text, sub, page, units, look);
        }

        Key sub(String sub) {
            return new Key(kind, text, sub, page, units, look);
        }

    }

    /**
     * A phone's or a tablet's keyboard, a tablet's in a scene whose shorter side is at least 600 px as Android's sw600dp,
     * each in portrait in a scene taller than wide and in landscape otherwise
     */
    enum Form {
        PHONE, PHONE_LANDSCAPE, TABLET, TABLET_LANDSCAPE;

        boolean landscape() {
            return this == PHONE_LANDSCAPE || this == TABLET_LANDSCAPE;
        }

        boolean tablet() {
            return this == TABLET || this == TABLET_LANDSCAPE;
        }

    }

    /**
     * [scene px] a layout's rows: the strip above them, their key height and the gap between them, the room below
     * the last; their pitch, the width less both sides over the units of a row but at most maxPitch, and the gap
     * between keys
     */
    record Metrics(double top, double keyHeight, double rowGap, double bottom, double side, double units, double maxPitch,
                   double gap) {

        double height(int rows) {
            return rows == 0 ? 0 : top + rows * keyHeight + (rows - 1) * rowGap + bottom;
        }

        double pitch(double width) {
            return Math.min((width - 2 * side) / units, maxPitch);
        }

    }

    /**
     * [scene px] the long-press list: an entry's cell, the room around the cells, the gap between its bottom and the
     * key row's top, and the most columns of a row. In one row in its order with the held letter over the key, or in
     * LatinIME's rows from the bottom, the first entry over the key and the others right and left of it in turn
     */
    record AccentMetrics(double cellWidth, double cellHeight, double padX, double padY, double above, int columns,
                         boolean oneRow) {
    }

    static Key letter(String letter) {
        return new Key(Kind.LETTER, letter, null, null, 1, "letter");
    }

    // a key per letter
    static List<Key> letters(String letters) {
        return letters.chars().mapToObj(letter -> letter(Character.toString(letter))).toList();
    }

    static Key text(String text) {
        return new Key(Kind.TEXT, text, null, null, 1, "letter");
    }

    // a key per character
    static List<Key> texts(String texts) {
        return texts.codePoints().mapToObj(text -> text(Character.toString(text))).toList();
    }

    // with the label, or the space bar's icon for none
    static Key space(String label) {
        return new Key(Kind.SPACE, label, null, null, 1, "space");
    }

    // a pad's digit with its letters, or the empty string for none
    static Key digit(String digit, String letters) {
        return text(digit).sub(letters).look("letter pad");
    }

    static Key shift() {
        return new Key(Kind.SHIFT, null, null, null, 1, "special");
    }

    static Key delete() {
        return new Key(Kind.DELETE, null, null, null, 1, "special");
    }

    static Key enter() {
        return new Key(Kind.ENTER, null, null, null, 1, "special");
    }

    static Key page(Page page, String label) {
        return new Key(Kind.PAGE, label, null, page, 1, "special");
    }

    static Key globe() {
        return new Key(Kind.GLOBE, null, null, null, 1, "letter");
    }

    // a key that does nothing, with the icon of that style class
    static Key inert(String icon) {
        return new Key(Kind.INERT, icon, null, null, 1, "special");
    }

    static Key gap(double units) {
        return new Key(Kind.GAP, null, null, null, units, "");
    }

    // [LatinIME] java/res/values/donottranslate.xml L81-125 and the KeyboardLayoutSet of method.xml's subtypes: the
    // language and region first, then the language
    static Family latinFamily(Locale locale) {
        return switch (locale.getLanguage() + "-" + locale.getCountry()) {
            case "de-CH", "fr-CH", "it-CH" -> Family.SWISS;
            case "nl-BE" -> Family.AZERTY;
            case "fr-CA" -> Family.QWERTY;
            default -> switch (locale.getLanguage()) {
                case "de", "cs", "hr", "hu" -> Family.QWERTZ;
                case "fr" -> Family.AZERTY;
                case "da", "fi", "nb", "sv", "et" -> Family.NORDIC;
                case "es", "ca", "gl", "eu" -> Family.SPANISH;
                default -> Family.QWERTY;
            };
        };
    }

    // [LatinIME] keyspec_{nordic,swiss}_row1_11, _row2_10 and _row2_11 and keyspec_spanish_row2_10 of
    // tools/make-keyboard-text/res/values-<lang>/donottranslate-more-keys.xml: row 1's extra key, then row 2's
    static List<String> extraLetters(Locale locale) {
        return switch (locale.getLanguage() + "-" + locale.getCountry()) {
            case "fr-CH" -> List.of("è", "éà");
            default -> switch (locale.getLanguage()) {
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

    // [LatinIME] rowkeys_<family>{1,2,3}.xml, a unit each: the family's three letter rows with the extra keys
    static List<List<Key>> letterRows(Family family, List<String> extra) {
        return switch (family) {
            case QWERTY -> List.of(letters("qwertyuiop"), letters("asdfghjkl"), letters("zxcvbnm"));
            case QWERTZ -> List.of(letters("qwertzuiop"), letters("asdfghjkl"), letters("yxcvbnm"));
            case AZERTY -> List.of(letters("azertyuiop"), letters("qsdfghjklm"), join(letters("wxcvbn"), texts("'")));
            case NORDIC -> List.of(letters("qwertyuiop" + extra.get(0)), letters("asdfghjkl" + extra.get(1)),
                    letters("zxcvbnm"));
            case SPANISH -> List.of(letters("qwertyuiop"), letters("asdfghjkl" + extra.get(1)), letters("zxcvbnm"));
            case SWISS -> List.of(letters("qwertzuiop" + extra.get(0)), letters("asdfghjkl" + extra.get(1)),
                    letters("yxcvbnm"));
        };
    }

    // [LatinIME] keyboard-<lang>.properties, converted from tools/make-keyboard-text/res/values-<lang>/
    // donottranslate-more-keys.xml: the letters' long-press lists in LatinIME's order, % where the key's hint goes;
    // none for another language
    static Map<String, List<String>> latinAccents(Locale locale) {
        var lists = new HashMap<String, List<String>>();
        try (var in = OnScreenKeyboardSkin.class.getResourceAsStream("keyboard-" + locale.getLanguage() + ".properties")) {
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
        return keys.stream().map(key -> key.wide(units)).toList();
    }

    // [pitch] the keys in the room of that many, a unit each where they fit
    static List<Key> share(List<Key> keys, int units) {
        return widen(keys, Math.min(1, (double) units / keys.size()));
    }

    // the keys and rows in one list each
    @SafeVarargs
    static <T> List<T> join(List<? extends T>... lists) {
        var joined = new ArrayList<T>();
        for (var list : lists) {
            joined.addAll(list);
        }
        return joined;
    }

    OnScreenKeyboardSkin(OnScreenKeyboard control) {
        super(control);
        panel.getStyleClass().add("panel");
        panel.setManaged(false);
        panel.setCache(cachesPanel());
        arrow.getStyleClass().add("arrow");
        arrow.setManaged(false);
        arrow.setMouseTransparent(true);
        frame.getStyleClass().add("frame");
        frame.setManaged(false);
        frame.setAutoSizeChildren(false);
        frame.getTransforms().add(grown);
        dismiss.setManaged(false);
        press.getStyleClass().add("press");
        press.setManaged(false);
        press.setMouseTransparent(true);
        press.setVisible(false);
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
        var check = new Region();
        check.getStyleClass().addAll("symbol", "done");
        done.getStyleClass().add("accessory-done");
        done.getChildren().add(check);
        done.setManaged(false);
        done.setPickOnBounds(false);
        done.setOnMouseClicked(event -> control.done());
        registerChangeListener(control.keysProperty(), obs -> {
            page = firstPage(keys());
            rebuild();
        });
        registerChangeListener(control.returnKeyProperty(), obs -> rebuild());
        registerChangeListener(control.localeProperty(), obs -> rebuild());
        registerChangeListener(control.shiftedProperty(), obs -> showShift());
        registerChangeListener(control.capsLockProperty(), obs -> showShift());
        registerChangeListener(control.accessoryProperty(), obs -> control.requestLayout());
        registerChangeListener(control.sceneProperty(), obs -> follow(control.getScene()));
        registerChangeListener(control.anchorProperty(), obs -> {
            followAnchor(control.getAnchor());
            updatePopover();
        });
        page = firstPage(keys());
        followAnchor(control.getAnchor());
        follow(control.getScene());
        rebuild();
    }

    /**
     * The page a layout opens on
     */
    abstract Page firstPage(Keys keys);

    /**
     * The rows of the keys' page, top to bottom
     */
    abstract List<List<Key>> rows(Keys keys, Page page, Form form);

    abstract Metrics metrics(Keys keys, Form form);

    /**
     * The icon's style class of the return key
     */
    abstract String returnIcon(ReturnKey returnKey);

    /**
     * Whether a letter shows in lower case while not shifted
     */
    abstract boolean showsLowerCase();

    /**
     * [scene px] places the glyph and the second text of a key the size, the second under, beside or above the glyph.
     * Each once, as a child moved twice in a layout asks for another
     */
    abstract void layoutSub(Key key, Text glyph, Text sub, double width, double height);

    /**
     * The held letter's long-press list in its order, empty for none
     */
    abstract List<String> accents(Key key);

    abstract AccentMetrics accentMetrics();

    /**
     * The letter layout of the language on this platform, LatinIME's by default
     */
    Family family(Locale locale) {
        return latinFamily(locale);
    }

    /**
     * Whether the layout shows in a popover at the anchor rather than docked
     */
    boolean popover(Keys keys, Form form) {
        return false;
    }

    /**
     * Whether the keys fade under the long-press list
     */
    boolean fadesKeys() {
        return false;
    }

    /**
     * Whether the panel with its keys draws as one cached texture
     */
    boolean cachesPanel() {
        return false;
    }

    /**
     * [scene px] the strip of the accessory with Done over the keys, 0 for none
     */
    double accessoryHeight() {
        return 0;
    }

    // [scene px] the key's icon in the middle, else its glyph and second text, in a key the size
    private void layoutKey(Key key, Region icon, Text glyph, Text sub, double width, double height) {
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

    // [scene px] the text's middle at the key's horizontal center and the height
    void center(Text text, double width, double y) {
        var bounds = text.getLayoutBounds();
        text.setLayoutX(snapPositionX((width - bounds.getWidth()) / 2 - bounds.getMinX()));
        text.setLayoutY(snapPositionY(y));
    }

    @Override
    public void dispose() {
        follow(null);
        followAnchor(null);
        stopPresenting();
        getSkinnable().setPopover(false);
        getSkinnable().pseudoClassStateChanged(POPOVER, false);
        super.dispose();
    }

    @Override
    protected double computePrefHeight(double width, double top, double right, double bottom, double left) {
        return popover ? 0 : metrics(keys(), form).height(rows.size()) + strip() + top + bottom;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        dismiss.setVisible(popover);
        arrow.setVisible(popover);
        if (popover) {
            panel.setVisible(true);
            done.setVisible(false);
            layoutPopover(x, y, width, height);
            return;
        }
        double panelHeight = metrics(keys(), form).height(rows.size());
        // on whole pixels, so its keys and its cache stay on them
        panel.resizeRelocate(x, snapPositionY(y + height - panelHeight), width, panelHeight);
        panel.setVisible(panelHeight > 0);
        double strip = strip();
        done.setVisible(strip > 0);
        if (strip > 0) {
            double size = snapSizeX(done.prefWidth(-1));
            done.resizeRelocate(snapPositionX(x + width - DONE_RIGHT - size),
                    snapPositionY(panel.getLayoutY() - strip + DONE_CENTER - size / 2), size, size);
        }
    }

    // [scene px] the accessory's, none without keys
    private double strip() {
        return rows.isEmpty() ? 0 : accessoryHeight();
    }

    // The card below the anchor where it fits, else above it, at its caret but within the margin; the arrow at the
    // caret and off the card's edges, the card's corner under it square as UIKit's
    private void layoutPopover(double x, double y, double width, double height) {
        var metrics = metrics(keys(), form);
        double cardWidth = snapSizeX(metrics.units() * metrics.maxPitch() + 2 * metrics.side());
        double cardHeight = snapSizeY(metrics.height(rows.size()));
        var control = getSkinnable();
        var anchor = control.getAnchor();
        Bounds at = anchor == null || anchor.getScene() == null ? new BoundingBox(x + width / 2, y, 0, 0)
                : control.sceneToLocal(anchor.getLocalToSceneTransform().transform(anchor.getLayoutBounds()));
        double arrowWidth = snapSizeX(arrow.prefWidth(-1));
        double arrowHeight = snapSizeY(arrow.prefHeight(-1));
        double tipX = at.getMinX() + CARET_X;
        boolean below = at.getMaxY() - CARET_Y + arrowHeight + cardHeight <= y + height - MARGIN
                || y + height - at.getMaxY() >= at.getMinY() - y;
        double tipY = below ? at.getMaxY() - CARET_Y : at.getMinY() + CARET_Y;
        double cardX = Numbers.clamp(tipX - cardWidth / 2, x + MARGIN, x + width - MARGIN - cardWidth);
        double cardY = below ? tipY + arrowHeight : tipY - arrowHeight - cardHeight;
        panel.resizeRelocate(snapPositionX(cardX), snapPositionY(cardY), cardWidth, cardHeight);
        double arrowX = Numbers.clamp(tipX, cardX + arrowWidth / 2, cardX + cardWidth - arrowWidth / 2);
        // its base a pixel into the card, so no seam shows between them
        arrow.resize(arrowWidth, arrowHeight);
        arrow.relocate(snapPositionX(arrowX - arrowWidth / 2),
                snapPositionY(below ? cardY - arrowHeight + 1 : cardY + cardHeight - 1));
        arrow.setRotate(below ? 0 : 180);
        double radius = cornerRadius();
        control.pseudoClassStateChanged(ABOVE, !below);
        control.pseudoClassStateChanged(CORNER_LEFT, arrowX - arrowWidth / 2 < cardX + radius);
        control.pseudoClassStateChanged(CORNER_RIGHT, arrowX + arrowWidth / 2 > cardX + cardWidth - radius);
        grown.setPivotX(arrowX);
        grown.setPivotY(tipY);
        dismiss.resizeRelocate(x, y, width, height);
    }

    // the card's round corners, one of which the arrow may square
    private double cornerRadius() {
        var background = panel.getBackground();
        if (background == null || background.getFills().isEmpty()) {
            return 0;
        }
        var radii = background.getFills().get(0).getRadii();
        return Math.max(Math.max(radii.getTopLeftHorizontalRadius(), radii.getTopRightHorizontalRadius()),
                Math.max(radii.getBottomLeftHorizontalRadius(), radii.getBottomRightHorizontalRadius()));
    }

    // the skin's choice for the keys and form, with an anchor to point at
    private void updatePopover() {
        boolean now = getSkinnable().getAnchor() != null && popover(keys(), form);
        if (now == popover) {
            return;
        }
        popover = now;
        var control = getSkinnable();
        control.setPopover(now);
        control.pseudoClassStateChanged(POPOVER, now);
        // the card's shadow and its squared corner drawn once, the press layer is above it
        frame.setCache(now);
        if (now) {
            present();
        } else {
            stopPresenting();
        }
        control.requestLayout();
    }

    // unmeasured: what animates. The 0.25 s and the curve are the iPad's popover pad's, the scale out of the arrow's tip
    // and the fade the other iPad popovers', without their ~1.5 % overshoot; reduced, only the fade
    private void present() {
        stopPresenting();
        var control = getSkinnable();
        if (!popover || !Motion.isOn(control)) {
            return;
        }
        double from = Motion.isReduced(control) ? 1 : 0;
        presenting = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(frame.opacityProperty(), 0),
                        new KeyValue(grown.xProperty(), from), new KeyValue(grown.yProperty(), from)),
                new KeyFrame(PRESENT, new KeyValue(frame.opacityProperty(), 1, EASE_IN_OUT),
                        new KeyValue(grown.xProperty(), 1, EASE_IN_OUT), new KeyValue(grown.yProperty(), 1, EASE_IN_OUT)));
        presenting.setOnFinished(event -> presenting = null);
        presenting.play();
    }

    private void stopPresenting() {
        if (presenting != null) {
            presenting.stop();
            presenting = null;
        }
        frame.setOpacity(1);
        grown.setX(1);
        grown.setY(1);
    }

    Form form() {
        return form;
    }

    Keys keys() {
        var keys = getSkinnable().getKeys();
        return keys != null ? keys : Keys.NONE;
    }

    Locale locale() {
        var locale = getSkinnable().getLocale();
        return locale != null ? locale : Locale.getDefault();
    }

    // the locale's three letter rows on this platform, a unit each
    List<List<Key>> letterRows() {
        return letterRows(family(locale()), extraLetters(locale()));
    }

    // the locale's LatinIME list of the letter, read once per language
    List<String> latinAccents(String letter) {
        if (!locale().getLanguage().equals(listsLanguage)) {
            listsLanguage = locale().getLanguage();
            lists = latinAccents(locale());
        }
        return lists.getOrDefault(letter, List.of());
    }

    // the number page's currency, measured with German
    String currency() {
        return locale().getLanguage().equals("de") ? "€" : "$";
    }

    // the keys of the page, as nodes in the order of the rows
    List<KeyNode> keyNodes() {
        return nodes;
    }

    private void rebuild() {
        hold.stop();
        showAccents(false);
        rows = rows(keys(), page, form);
        nodes.clear();
        for (var row : rows) {
            for (var key : row) {
                if (key.kind() != Kind.GAP) {
                    nodes.add(new KeyNode(key));
                }
            }
        }
        showShift();
        panel.children().setAll(nodes);
        // in place of the other theme's skin's parts, which Control leaves when the skin changes
        getChildren().setAll(dismiss, frame, press, fade, callout, accents, done);
        updatePopover();
        getSkinnable().requestLayout();
    }

    private void showShift() {
        boolean shifted = getSkinnable().isShifted();
        for (var node : nodes) {
            node.showShift(shifted, getSkinnable().isCapsLock());
        }
    }

    // each time it comes into a scene its popover shows anew
    private void follow(Scene scene) {
        if (followed != null) {
            followed.widthProperty().removeListener(sceneSize);
            followed.heightProperty().removeListener(sceneSize);
        }
        followed = scene;
        if (scene != null) {
            scene.widthProperty().addListener(sceneSize);
            scene.heightProperty().addListener(sceneSize);
        }
        orient();
        if (scene != null) {
            present();
        } else {
            stopPresenting();
        }
    }

    // the popover moves with its anchor, e.g. in a scroll or the root's layout
    private void followAnchor(Node anchor) {
        if (followedAnchor != null) {
            followedAnchor.localToSceneTransformProperty().removeListener(anchorMoved);
            followedAnchor.layoutBoundsProperty().removeListener(anchorMoved);
        }
        followedAnchor = anchor;
        if (anchor != null) {
            anchor.localToSceneTransformProperty().addListener(anchorMoved);
            anchor.layoutBoundsProperty().addListener(anchorMoved);
        }
    }

    private void orient() {
        double width = followed != null ? followed.getWidth() : 0;
        double height = followed != null ? followed.getHeight() : 0;
        var now = Math.min(width, height) >= TABLET_SIDE
                ? width > height ? Form.TABLET_LANDSCAPE : Form.TABLET
                : width > height ? Form.PHONE_LANDSCAPE : Form.PHONE;
        if (now != form) {
            form = now;
            getSkinnable().pseudoClassStateChanged(LANDSCAPE, now.landscape());
            getSkinnable().pseudoClassStateChanged(TABLET, now.tablet());
            rebuild();
        }
    }

    private void tap(Key key, MouseEvent event) {
        if (chose) {
            return;
        }
        var control = getSkinnable();
        switch (key.kind()) {
            case LETTER, TEXT -> control.type(key.text());
            case SPACE -> control.type(" ");
            case SHIFT -> control.shift(event.getClickCount());
            case DELETE -> control.delete();
            case ENTER -> control.enter();
            case PAGE, GLOBE, INERT, GAP -> {
            }
        }
    }

    // a page key's page, as both platforms switch at the touch, else the key held
    private void touch(KeyNode key) {
        if (key.key().kind() == Kind.PAGE) {
            page = key.key().page();
            rebuild();
        } else {
            press(key);
            chose = false;
            if (key.key().kind() == Kind.LETTER && !accents(key.key()).isEmpty()) {
                // unmeasured: the delay, round 4's shots ~0.3 s after the touch show the list open on both phones
                hold.start(Duration.seconds(0.3));
            }
        }
    }

    // the held key's long-press list over its row in place of the callout, inside the keyboard, its letter or else its
    // first entry highlighted
    private void openAccents() {
        var key = press.node;
        var entries = accents(key.key());
        var metrics = accentMetrics();
        int count = entries.size();
        double width = getSkinnable().getWidth();
        double center = panel.getLayoutX() + key.getLayoutX() + key.getWidth() / 2;
        int start = Math.max(0, entries.indexOf(key.key().text()));
        double[] columns = new double[count];
        int[] rowOf = new int[count];
        int rowCount;
        int columnCount;
        int left;
        if (metrics.oneRow()) {
            rowCount = 1;
            columnCount = count;
            left = start;
            for (int i = 0; i < count; i++) {
                columns[i] = i;
            }
        } else {
            // [LatinIME] MoreKeysKeyboard.MoreKeysKeyboardParams: setParameters, getOptimizedColumns,
            // getAutomaticColumnPos and getAutoOrderTopRowAdjustment
            int most = metrics.columns();
            rowCount = (count + most - 1) / most;
            columnCount = Math.min(count, most);
            while (count % columnCount != 0 && columnCount - count % columnCount >= rowCount) {
                columnCount--;
            }
            int leftRoom = (int) (center / metrics.cellWidth());
            int rightRoom = (int) ((width - center) / metrics.cellWidth());
            left = (columnCount - 1) / 2;
            int right = columnCount - left;
            if (left > leftRoom) {
                left = leftRoom;
                right = columnCount - left;
            } else if (right > rightRoom + 1) {
                right = rightRoom + 1;
                left = columnCount - right;
            }
            int top = count % columnCount == 0 ? columnCount : count % columnCount;
            boolean halfLeft = rowCount > 1 && top % 2 == 0 && top != columnCount && left > 0 && right > 1;
            for (int i = 0; i < count; i++) {
                rowOf[i] = i / columnCount;
                boolean topRow = rowOf[i] == rowCount - 1;
                columns[i] = left + latinColumn(i % columnCount, left, right) - (topRow && halfLeft ? 0.5 : 0);
            }
        }
        double listWidth = columnCount * metrics.cellWidth() + 2 * metrics.padX();
        double listHeight = rowCount * metrics.cellHeight() + 2 * metrics.padY();
        double x = Math.max(0, Math.min(center - (left + 0.5) * metrics.cellWidth() - metrics.padX(), width - listWidth));
        double y = panel.getLayoutY() + key.getLayoutY() - metrics.above() - listHeight;
        accents.show(entries, columns, rowOf, rowCount, metrics, getSkinnable().isShifted());
        accents.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(listWidth), snapSizeY(listHeight));
        accents.highlight(start);
        keyBottom = panel.getLayoutY() + key.getLayoutY() + key.getHeight();
        fade.resizeRelocate(panel.getLayoutX(), panel.getLayoutY(), panel.getWidth(), panel.getHeight());
        showAccents(true);
    }

    // [LatinIME] getAutomaticColumnPos: the column of a row's n-th entry from its first, right of it and then left in
    // turn while there is room on that side
    private static int latinColumn(int n, int left, int right) {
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

    private void showAccents(boolean show) {
        accents.setVisible(show);
        fade.setVisible(show && fadesKeys());
        if (show) {
            callout.setVisible(false);
        }
    }

    // the entry under the finger highlighted, none off the list and the held key under it
    private void drag(MouseEvent event) {
        if (accents.isVisible()) {
            var at = getSkinnable().sceneToLocal(event.getSceneX(), event.getSceneY());
            double x = at.getX() - accents.getLayoutX();
            double y = at.getY() - accents.getLayoutY();
            boolean inside = x >= 0 && x <= accents.getWidth() && y >= 0 && at.getY() <= keyBottom;
            accents.highlight(inside ? accents.entryAt(x, y) : -1);
        }
    }

    // the highlighted entry typed if the list shows, the layers hidden
    private void release() {
        hold.stop();
        if (accents.isVisible()) {
            chose = true;
            String entry = accents.highlighted();
            showAccents(false);
            if (entry != null) {
                getSkinnable().type(entry);
            }
        }
        press(null);
    }

    // the key in its pressed look over it while held and the callout above it, none for null
    private void press(KeyNode key) {
        boolean calls = key != null && key.typesOne();
        if (key != null) {
            double keyX = panel.getLayoutX() + key.getLayoutX();
            double keyY = panel.getLayoutY() + key.getLayoutY();
            press.getStyleClass().setAll("press");
            press.getStyleClass().addAll(key.getStyleClass().subList(1, key.getStyleClass().size()));
            if (calls) {
                press.getStyleClass().add("called");
                if (key.key().kind() == Kind.TEXT) {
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
     * The held key's character above it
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
     * The long-press list, a cell per entry, the highlighted one selected
     */
    private static final class Accents extends Region {

        // the entries in the shift's case
        void show(List<String> entries, double[] columns, int[] rows, int rowCount, AccentMetrics metrics,
                  boolean shifted) {
            this.entries = entries;
            this.columns = columns;
            this.rows = rows;
            this.rowCount = rowCount;
            this.metrics = metrics;
            var cells = new ArrayList<Node>();
            for (var entry : entries) {
                var glyph = new Text(shifted && entry.codePointCount(0, entry.length()) == 1
                        ? Character.toString(Character.toUpperCase(entry.codePointAt(0))) : entry);
                glyph.getStyleClass().add("glyph");
                var cell = new StackPane(glyph);
                cell.getStyleClass().add("accent");
                cells.add(cell);
            }
            getChildren().setAll(cells);
            highlighted = -1;
        }

        // [px from its corner] the nearest entry of the row at the height
        int entryAt(double x, double y) {
            int row = rowCount - 1 - (int) Math.floor((y - metrics.padY()) / metrics.cellHeight());
            row = Math.max(0, Math.min(rowCount - 1, row));
            int nearest = -1;
            for (int i = 0; i < entries.size(); i++) {
                if (rows[i] == row && (nearest < 0 || Math.abs(centerX(i) - x) < Math.abs(centerX(nearest) - x))) {
                    nearest = i;
                }
            }
            return nearest;
        }

        // the entry, -1 for none
        void highlight(int index) {
            highlighted = index;
            for (int i = 0; i < getChildren().size(); i++) {
                getChildren().get(i).pseudoClassStateChanged(SELECTED, i == index);
            }
        }

        String highlighted() {
            return highlighted < 0 ? null : entries.get(highlighted);
        }

        private double centerX(int i) {
            return metrics.padX() + (columns[i] + 0.5) * metrics.cellWidth();
        }

        @Override
        protected void layoutChildren() {
            for (int i = 0; i < entries.size(); i++) {
                double y = metrics.padY() + (rowCount - 1 - rows[i]) * metrics.cellHeight();
                getChildren().get(i).resizeRelocate(snapPositionX(centerX(i) - metrics.cellWidth() / 2),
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
     * The held key drawn again, its fill with its glyph, icon or text and second text, the nodes kept for the next
     */
    private final class Press extends Region {

        Press() {
            glyph.getStyleClass().add("glyph");
            glyph.setTextOrigin(VPos.CENTER);
            sub.getStyleClass().add("sub");
            sub.setTextOrigin(VPos.CENTER);
            getChildren().addAll(glyph, sub, icon);
        }

        void show(KeyNode node) {
            held = node.key();
            showsIcon = node.icon != null;
            glyph.setVisible(!showsIcon);
            glyph.setText(showsIcon ? null : node.glyph.getText());
            sub.setVisible(held.sub() != null);
            sub.setText(held.sub());
            icon.setVisible(showsIcon);
            if (showsIcon) {
                icon.getStyleClass().setAll("symbol", node.label());
            }
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            if (held != null) {
                layoutKey(held, showsIcon ? icon : null, glyph, sub, getWidth(), getHeight());
            }
        }

        private final Text glyph = new Text();
        private final Text sub = new Text();
        private final Region icon = new Region();
        private KeyNode node;
        private Key held;
        private boolean showsIcon;

    }

    /**
     * The keys in their rows, its fill between them
     */
    private final class Panel extends Region {

        ObservableList<Node> children() {
            return getChildren();
        }

        @Override
        protected void layoutChildren() {
            var metrics = metrics(keys(), form);
            double width = getWidth();
            double pitch = metrics.pitch(width);
            double rowY = metrics.top();
            int index = 0;
            for (var row : rows) {
                double units = row.stream().mapToDouble(Key::units).sum();
                double keyX = (width - units * pitch) / 2;
                for (var key : row) {
                    double keyWidth = key.units() * pitch;
                    if (key.kind() != Kind.GAP) {
                        nodes.get(index++).resizeRelocate(snapPositionX(keyX + metrics.gap() / 2), snapPositionY(rowY),
                                snapSizeX(keyWidth - metrics.gap()), snapSizeY(metrics.keyHeight()));
                    }
                    keyX += keyWidth;
                }
                rowY += metrics.keyHeight() + metrics.rowGap();
            }
        }

    }

    /**
     * A key's fill with its glyph, icon or text and an optional second text
     */
    final class KeyNode extends Region {

        KeyNode(Key key) {
            this.key = key;
            getStyleClass().add("key");
            getStyleClass().addAll(key.look().split(" "));
            switch (key.kind()) {
                case SHIFT, DELETE, GLOBE -> icon(key.kind().name().toLowerCase());
                case INERT -> icon(key.text());
                case ENTER -> {
                    getStyleClass().add("return-" + getSkinnable().getReturnKey().name().toLowerCase());
                    icon(returnIcon(getSkinnable().getReturnKey()));
                }
                case SPACE -> {
                    if (key.text() == null) {
                        icon("space");
                    } else {
                        glyph();
                    }
                }
                default -> glyph();
            }
            if (key.sub() != null) {
                sub.getStyleClass().add("sub");
                sub.setTextOrigin(VPos.CENTER);
                sub.setText(key.sub());
                getChildren().add(sub);
            }
            setOnMouseClicked(event -> tap(key, event));
            setOnMousePressed(event -> touch(this));
            // a press's drags stay with its key, also over the list above it
            setOnMouseDragged(event -> drag(event));
            setOnMouseReleased(event -> release());
        }

        Key key() {
            return key;
        }

        // a letter's or a character's key, not a pad's
        boolean typesOne() {
            return (key.kind() == Kind.LETTER || key.kind() == Kind.TEXT) && !getStyleClass().contains("pad")
                    && key.text().codePointCount(0, key.text().length()) == 1;
        }

        // what it shows: its glyph's text, or its icon's style class
        String label() {
            return icon != null ? icon.getStyleClass().get(1) : glyph.getText();
        }

        private void glyph() {
            glyph.getStyleClass().add("glyph");
            glyph.setTextOrigin(VPos.CENTER);
            getChildren().add(glyph);
        }

        private void icon(String name) {
            icon = new Region();
            icon.getStyleClass().addAll("symbol", name);
            getChildren().add(icon);
        }

        void showShift(boolean shifted, boolean capsLock) {
            if (key.kind() == Kind.SHIFT) {
                icon.getStyleClass().set(1, capsLock ? "caps-lock" : shifted ? "shift-on" : "shift");
            } else if (key.kind() == Kind.LETTER) {
                glyph.setText(shifted || !showsLowerCase() ? key.text().toUpperCase() : key.text());
            } else if (icon == null) {
                glyph.setText(key.text());
            }
        }

        @Override
        protected void layoutChildren() {
            layoutKey(key, icon, glyph, sub, getWidth(), getHeight());
        }

        private final Key key;
        private final Text glyph = new Text();
        private final Text sub = new Text();
        private Region icon;

    }

    private final Panel panel = new Panel();
    // the popover's arrow, pointing up, and the card's shadow around both
    private final Region arrow = new Region();
    private final Group frame = new Group(arrow, panel);
    // the frame's scale about the arrow's tip while the popover shows
    private final Scale grown = new Scale();
    // UIKit's PopoverDismissRegion around the popover
    private final Region dismiss = Scrim.dismissing(() -> getSkinnable().done());
    private final Press press = new Press();
    private final Callout callout = new Callout();
    private final Region fade = new Region();
    private final Accents accents = new Accents();
    private final Delay hold = new Delay(this::openAccents);
    private final StackPane done = new StackPane();
    private final List<KeyNode> nodes = new ArrayList<>();
    private final InvalidationListener sceneSize = obs -> orient();
    private final InvalidationListener anchorMoved = obs -> getSkinnable().requestLayout();
    private List<List<Key>> rows = List.of();
    private Page page;
    private Scene followed;
    private Node followedAnchor;
    private Form form = Form.PHONE;
    private boolean popover;
    // its entrance, also for the tests
    Animation presenting;
    private String listsLanguage;
    private Map<String, List<String>> lists;
    // [scene px] the held key's bottom, where the list's room ends
    private double keyBottom;
    // whether the press's release typed from the list or nothing, so that its click types nothing
    private boolean chose;

    // [pt] the iPhone's, the one skin with the strip: Done's right edge from the keyboard's, its center below the
    // strip's top
    private static final double DONE_RIGHT = 15.7;
    private static final double DONE_CENTER = 23.7;
    private static final double TABLET_SIDE = 600;
    // [pt] the iPad 11"'s number pad, scratch/parity/keyboard/ipad/02-number-default.png at 2x: the arrow's tip 8.75
    // right of the empty field's left edge and 8.5 above its bottom, at its caret, the card 10 from the screen's edge
    private static final double CARET_X = 8.75;
    private static final double CARET_Y = 8.5;
    private static final double MARGIN = 10;
    // the iPad's popover pad, measured
    private static final Duration PRESENT = Duration.seconds(0.25);
    private static final Interpolator EASE_IN_OUT = Interpolator.SPLINE(0.42, 0, 0.58, 1);
    private static final PseudoClass LANDSCAPE = PseudoClass.getPseudoClass("landscape");
    private static final PseudoClass TABLET = PseudoClass.getPseudoClass("tablet");
    private static final PseudoClass POPOVER = PseudoClass.getPseudoClass("popover");
    private static final PseudoClass ABOVE = PseudoClass.getPseudoClass("above");
    private static final PseudoClass CORNER_LEFT = PseudoClass.getPseudoClass("corner-left");
    private static final PseudoClass CORNER_RIGHT = PseudoClass.getPseudoClass("corner-right");
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
