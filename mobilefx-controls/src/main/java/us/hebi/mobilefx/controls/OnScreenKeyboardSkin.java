package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.SkinBase;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.util.ArrayList;
import java.util.List;

/**
 * The keys of an {@link OnScreenKeyboard} in rows on a panel at its bottom, from the layout a skin gives for its keys,
 * page and orientation, at the metrics the skin measured for that layout. The panel takes the touches between the keys,
 * the control none above it. A key types on a click, so a press that slides off it types nothing. A held key shows in
 * a layer above the panel: its highlight over it and, for a key that types one character, the callout with that
 * character above it, shared nodes moved to the key, so a skin may draw the panel as one cached texture, which the
 * keyboard's slide only moves and a press leaves as it is. iOS's accessory adds a strip over the keys with Done in it.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
abstract class OnScreenKeyboardSkin extends SkinBase<OnScreenKeyboard> {

    /**
     * The pages of a layout: its letters or pad, the digits and punctuation, and further symbols
     */
    enum Page {LETTERS, NUMBERS, SYMBOLS}

    enum Kind {LETTER, TEXT, SPACE, SHIFT, DELETE, ENTER, PAGE, GLOBE, GAP}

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

    static Key gap(double units) {
        return new Key(Kind.GAP, null, null, null, units, "");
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
        press.getStyleClass().add("press");
        press.setManaged(false);
        press.setMouseTransparent(true);
        press.setVisible(false);
        callout.getStyleClass().add("callout");
        callout.setManaged(false);
        callout.setMouseTransparent(true);
        callout.setVisible(false);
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
        registerChangeListener(control.shiftedProperty(), obs -> showShift());
        registerChangeListener(control.capsLockProperty(), obs -> showShift());
        registerChangeListener(control.accessoryProperty(), obs -> control.requestLayout());
        registerChangeListener(control.sceneProperty(), obs -> follow(control.getScene()));
        page = firstPage(keys());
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
    abstract List<List<Key>> rows(Keys keys, Page page, boolean landscape);

    abstract Metrics metrics(Keys keys, boolean landscape);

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

    // [scene px] the text's middle at the key's horizontal center and the height
    void center(Text text, double width, double y) {
        var bounds = text.getLayoutBounds();
        text.setLayoutX(snapPositionX((width - bounds.getWidth()) / 2 - bounds.getMinX()));
        text.setLayoutY(snapPositionY(y));
    }

    @Override
    public void dispose() {
        follow(null);
        super.dispose();
    }

    @Override
    protected double computePrefHeight(double width, double top, double right, double bottom, double left) {
        return metrics(keys(), landscape).height(rows.size()) + strip() + top + bottom;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double panelHeight = metrics(keys(), landscape).height(rows.size());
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

    Keys keys() {
        var keys = getSkinnable().getKeys();
        return keys != null ? keys : Keys.NONE;
    }

    // the keys of the page, as nodes in the order of the rows
    List<KeyNode> keyNodes() {
        return nodes;
    }

    private void rebuild() {
        rows = rows(keys(), page, landscape);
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
        getChildren().setAll(panel, press, callout, done);
        getSkinnable().requestLayout();
    }

    private void showShift() {
        boolean shifted = getSkinnable().isShifted();
        for (var node : nodes) {
            node.showShift(shifted, getSkinnable().isCapsLock());
        }
    }

    // portrait in a scene taller than wide, landscape otherwise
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
    }

    private void orient() {
        boolean now = followed != null && followed.getWidth() > followed.getHeight();
        if (now != landscape) {
            landscape = now;
            getSkinnable().pseudoClassStateChanged(LANDSCAPE, now);
            rebuild();
        }
    }

    private void tap(Key key, MouseEvent event) {
        var control = getSkinnable();
        switch (key.kind()) {
            case LETTER, TEXT -> control.type(key.text());
            case SPACE -> control.type(" ");
            case SHIFT -> control.shift(event.getClickCount());
            case DELETE -> control.delete();
            case ENTER -> control.enter();
            case PAGE -> {
                page = key.page();
                rebuild();
            }
            case GLOBE, GAP -> {
            }
        }
    }

    // the key's highlight over it while held and the callout above it, none for null
    private void press(KeyNode key) {
        boolean calls = key != null && key.typesOne();
        if (key != null) {
            double keyX = panel.getLayoutX() + key.getLayoutX();
            double keyY = panel.getLayoutY() + key.getLayoutY();
            press.getStyleClass().setAll("press");
            press.getStyleClass().addAll(key.getStyleClass().subList(1, key.getStyleClass().size()));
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
     * The keys in their rows, its fill between them
     */
    private final class Panel extends Region {

        ObservableList<Node> children() {
            return getChildren();
        }

        @Override
        protected void layoutChildren() {
            var metrics = metrics(keys(), landscape);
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
            setOnMousePressed(event -> press(this));
            setOnMouseReleased(event -> press(null));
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
            double width = getWidth();
            double height = getHeight();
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

        private final Key key;
        private final Text glyph = new Text();
        private final Text sub = new Text();
        private Region icon;

    }

    private final Panel panel = new Panel();
    private final Region press = new Region();
    private final Callout callout = new Callout();
    private final StackPane done = new StackPane();
    private final List<KeyNode> nodes = new ArrayList<>();
    private final InvalidationListener sceneSize = obs -> orient();
    private List<List<Key>> rows = List.of();
    private Page page;
    private Scene followed;
    private boolean landscape;

    // [pt] the iPhone's, the one skin with the strip: Done's right edge from the keyboard's, its center below the
    // strip's top
    private static final double DONE_RIGHT = 15.7;
    private static final double DONE_CENTER = 23.7;
    private static final PseudoClass LANDSCAPE = PseudoClass.getPseudoClass("landscape");

}
