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
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/**
 * Shows the picture of a person in a circle, or the initials (style class "initials") on a tint if there is no picture.
 * The initials are the first letters of the first and the last word of the name, unless the app sets a different text,
 * such as the model of a device. Screen readers read the name.
 * <p>
 * The size is a style class ("small", "medium", or "large"), and the theme sets the dimensions. A text with more than
 * two letters gets the pseudo-class :long for a smaller font that fits into the circle.
 * <p>
 * The default tint depends on the platform (-color-avatar-bg and -color-avatar-fg). With colorByName
 * (-mobile-color-by-name) the avatar gets one of eight tones from the theme, and the same name always has the same
 * tone.
 * <p>
 * Similar to the avatar of Material 3 and to the monogram of Contacts on iOS.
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
        // drawn as a pattern fill in the circle of the theme. A clip would cost two offscreen passes on every frame.
        view.getStyleClass().add("image");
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
     * The name of the person. It is used for the initials and read by screen readers.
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
     * A text that replaces the initials of the name, up to three letters, such as "T25". The default is null, which
     * shows the initials of the name.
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
     * The picture, cropped to a square around the center. The initials are shown until it is loaded, and also if
     * loading fails.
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
     * The size of the avatar as defined by the theme. The default is MEDIUM.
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
     * Whether the avatar uses one of the eight tones of the theme, selected by the name, instead of the tint of the
     * platform (-mobile-color-by-name in a stylesheet). The default is false.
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
     * The first letters of the first and the last word of a name in upper case, or an empty string if there are none
     */
    static String getInitials(String name) {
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
     * The tone of the theme for a name, from 1 to 8. It uses the top bits of the hash of the name times the golden
     * ratio, so names that only differ in a letter or two get different tones in most cases.
     */
    static int getTone(String name) {
        return ((name == null ? 0 : name.hashCode()) * 0x9E3779B9 >>> 29) + 1;
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.TEXT) {
            return getAccessibleText() != null ? getAccessibleText() : getName() != null ? getName() : text.getText();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    // a circle in the center of the area inside the padding, so a ring of the background can show around it
    @Override
    protected void layoutChildren() {
        double width = getWidth() - snappedLeftInset() - snappedRightInset();
        double height = getHeight() - snappedTopInset() - snappedBottomInset();
        double diameter = Math.max(0, Math.min(width, height));
        double x = snappedLeftInset() + (width - diameter) / 2;
        double y = snappedTopInset() + (height - diameter) / 2;
        text.resizeRelocate(x, y, diameter, diameter);
        view.resizeRelocate(x, y, diameter, diameter);
    }

    private void update() {
        var picture = getImage();
        boolean shown = picture != null && !picture.isError() && picture.getProgress() >= 1;
        view.setImage(shown ? picture : null);
        view.setVisible(shown);
        String shownText = getInitials() != null ? getInitials() : getInitials(getName());
        text.setText(shownText);
        text.setVisible(!shown);
        pseudoClassStateChanged(LONG, shownText.codePointCount(0, shownText.length()) > 2);
        int tone = isColorByName() ? getTone(getName()) : 0;
        for (int i = 0; i < TONES.length; i++) {
            pseudoClassStateChanged(TONES[i], i + 1 == tone);
        }
        requestLayout();
    }

    // there is no listener on a loaded image, so a shared image holds no reference to the avatar
    private static boolean isLoaded(Image image) {
        return image.getProgress() >= 1 || image.isError();
    }

    private void removeImageListener(Image image) {
        image.progressProperty().removeListener(onLoaded);
        image.errorProperty().removeListener(onLoaded);
    }

    private final Label text = new Label();
    private final ImageRegion view = new ImageRegion();
    private final InvalidationListener onLoaded = obs -> {
        if (getImage() != null && isLoaded(getImage())) {
            removeImageListener(getImage());
        }
        update();
    };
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
                removeImageListener(old);
            }
            old = get();
            if (old != null && !isLoaded(old)) {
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
    private static final CssMetaData<Avatar, Boolean> COLOR_BY_NAME = Css.createBoolean("-mobile-color-by-name", false,
            avatar -> avatar.colorByName);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            COLOR_BY_NAME);

}
