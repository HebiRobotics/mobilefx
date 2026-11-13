package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableProperty;
import javafx.geometry.Rectangle2D;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/**
 * Avatar: a person's picture in a circle, or without one the initials of their name ("initials") on a tint, after
 * M3's avatar and the iOS Contacts monogram. The initials are those of the first and the last word, as Contacts
 * writes them, or a short text of the app's own ("initials"), e.g. a device's model. The size is a style class
 * ("small", "medium", "large") that the theme gives its measures, a text of more than two letters takes the
 * pseudo-class :long for a smaller type that fits the circle, and a screen reader says the name. The tint is the
 * platform's one (-color-avatar-bg and -color-avatar-fg), or with colorByName (-mobile-color-by-name) one of the
 * theme's eight tones, the same for the same name.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Avatar extends Region {

    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Size {SMALL, MEDIUM, LARGE}

    public Avatar() {
        getStyleClass().addAll("avatar", "medium");
        setAccessibleRole(AccessibleRole.TEXT);
        text.getStyleClass().add("initials");
        view.getStyleClass().add("image");
        view.setClip(clip);
        getChildren().addAll(text, view);
        update();
    }

    public Avatar(String name) {
        this();
        setName(name);
    }

    public Avatar(String name, Image image) {
        this(name);
        setImage(image);
    }

    /**
     * Whose avatar it is, which the initials and a screen reader take
     */
    public final StringProperty nameProperty() {
        return name;
    }

    public final String getName() {
        return name.get();
    }

    public final void setName(String value) {
        name.set(value);
    }

    /**
     * The text in place of the initials of the name, up to three letters, e.g. "T25"; null for those of the name
     */
    public final StringProperty initialsProperty() {
        return initials;
    }

    public final String getInitials() {
        return initials.get();
    }

    public final void setInitials(String value) {
        initials.set(value);
    }

    /**
     * The picture, cut to a square in its middle, instead of the initials while it is loaded and without an error
     */
    public final ObjectProperty<Image> imageProperty() {
        return image;
    }

    public final Image getImage() {
        return image.get();
    }

    public final void setImage(Image value) {
        image.set(value);
    }

    /**
     * The style class of the theme's size, MEDIUM by default
     */
    public final ObjectProperty<Size> sizeProperty() {
        return size;
    }

    public final Size getSize() {
        return size.get();
    }

    public final void setSize(Size value) {
        size.set(value);
    }

    /**
     * Whether the initials take one of the theme's eight tones by the name instead of the platform's tint, false by
     * default; -mobile-color-by-name in a stylesheet
     */
    public final BooleanProperty colorByNameProperty() {
        return colorByName;
    }

    public final boolean isColorByName() {
        return colorByName.get();
    }

    public final void setColorByName(boolean value) {
        colorByName.set(value);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    /**
     * The first letters of the first and the last word of a name, upper case, empty for none
     */
    static String initials(String name) {
        if (name == null) {
            return "";
        }
        String first = null;
        String last = null;
        for (String word : name.trim().split("\\s+")) {
            if (!word.isEmpty() && Character.isLetterOrDigit(word.codePointAt(0))) {
                String letter = new String(Character.toChars(word.codePointAt(0)));
                if (first == null) {
                    first = letter;
                } else {
                    last = letter;
                }
            }
        }
        return first == null ? "" : (first + (last == null ? "" : last)).toUpperCase(Locale.getDefault());
    }

    /**
     * The theme's tone for a name, 1 to 8: the top bits of its hash times the golden ratio, which spreads names that
     * differ in a letter or two
     */
    static int tone(String name) {
        return ((name == null ? 0 : name.hashCode()) * 0x9E3779B9 >>> 29) + 1;
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.TEXT) {
            return getAccessibleText() != null ? getAccessibleText() : getName() != null ? getName() : text.getText();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    // a circle in the middle of the box within the padding, which a ring of the background can show around
    @Override
    protected void layoutChildren() {
        double width = getWidth() - snappedLeftInset() - snappedRightInset();
        double height = getHeight() - snappedTopInset() - snappedBottomInset();
        double diameter = Math.max(0, Math.min(width, height));
        double x = snappedLeftInset() + (width - diameter) / 2;
        double y = snappedTopInset() + (height - diameter) / 2;
        text.resizeRelocate(x, y, diameter, diameter);
        var picture = getImage();
        if (picture != null && picture.getWidth() > 0 && picture.getHeight() > 0) {
            double side = Math.min(picture.getWidth(), picture.getHeight());
            view.setViewport(new Rectangle2D((picture.getWidth() - side) / 2, (picture.getHeight() - side) / 2, side, side));
        }
        view.setFitWidth(diameter);
        view.setFitHeight(diameter);
        view.relocate(x, y);
        clip.setCenterX(diameter / 2);
        clip.setCenterY(diameter / 2);
        clip.setRadius(diameter / 2);
    }

    private void update() {
        var picture = getImage();
        boolean shown = picture != null && !picture.isError() && picture.getProgress() >= 1;
        view.setImage(shown ? picture : null);
        view.setVisible(shown);
        String shownText = getInitials() != null ? getInitials() : initials(getName());
        text.setText(shownText);
        text.setVisible(!shown);
        pseudoClassStateChanged(LONG, shownText.codePointCount(0, shownText.length()) > 2);
        int tone = isColorByName() ? tone(getName()) : 0;
        for (int i = 0; i < TONES.length; i++) {
            pseudoClassStateChanged(TONES[i], i + 1 == tone);
        }
        requestLayout();
    }

    private final Label text = new Label();
    private final ImageView view = new ImageView();
    private final Circle clip = new Circle();
    private final InvalidationListener onLoaded = obs -> update();
    private final StringProperty name = new SimpleStringProperty(this, "name") {
        @Override
        protected void invalidated() {
            update();
        }
    };
    private final StringProperty initials = new SimpleStringProperty(this, "initials") {
        @Override
        protected void invalidated() {
            update();
        }
    };
    private final ObjectProperty<Image> image = new SimpleObjectProperty<>(this, "image") {
        private Image old;

        @Override
        protected void invalidated() {
            if (old != null) {
                old.progressProperty().removeListener(onLoaded);
                old.errorProperty().removeListener(onLoaded);
            }
            old = get();
            if (old != null) {
                old.progressProperty().addListener(onLoaded);
                old.errorProperty().addListener(onLoaded);
            }
            update();
        }
    };
    private final ObjectProperty<Size> size = new SimpleObjectProperty<>(this, "size", Size.MEDIUM) {
        private Size old = Size.MEDIUM;

        @Override
        protected void invalidated() {
            getStyleClass().remove(old.name().toLowerCase(Locale.ROOT));
            old = get() == null ? Size.MEDIUM : get();
            getStyleClass().add(old.name().toLowerCase(Locale.ROOT));
        }
    };
    private final StyleableBooleanProperty colorByName = new SimpleStyleableBooleanProperty(COLOR_BY_NAME, this, "colorByName") {
        @Override
        protected void invalidated() {
            update();
        }
    };
    private static final PseudoClass LONG = PseudoClass.getPseudoClass("long");
    private static final PseudoClass[] TONES = IntStream.rangeClosed(1, 8)
            .mapToObj(i -> PseudoClass.getPseudoClass("tone-" + i))
            .toArray(PseudoClass[]::new);
    private static final CssMetaData<Avatar, Boolean> COLOR_BY_NAME = new CssMetaData<>("-mobile-color-by-name",
            StyleConverter.getBooleanConverter(), false) {
        @Override
        public boolean isSettable(Avatar avatar) {
            return !avatar.colorByName.isBound();
        }

        @Override
        public StyleableProperty<Boolean> getStyleableProperty(Avatar avatar) {
            return avatar.colorByName;
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(Region.getClassCssMetaData());
        list.add(COLOR_BY_NAME);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
