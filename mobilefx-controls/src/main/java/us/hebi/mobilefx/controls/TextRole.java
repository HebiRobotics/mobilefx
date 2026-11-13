package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.Label;

import java.util.Locale;
import java.util.Objects;

/**
 * The role a text plays, with its size at the platform's default text size as in the themes' _type.scss
 * (iOS Dynamic Type at Large, Material 3's sp as px). The controls give their text the role's style class
 * "type-&lt;role&gt;", which {@link FontScaleSheet} sizes for the system's text size. The class sets the size,
 * and the weight of a role that is not regular; the color and other weights come from the control's own rules.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public enum TextRole {

    BODY(17, 16),
    /** A value beside its name, e.g. the detail of a settings row */
    VALUE(17, 14),
    /** Subheadline on iOS, Body Medium on Android, e.g. the subtitle of a list item */
    SECONDARY(15, 14),
    /** Flat buttons and swipe actions */
    LABEL(15, 14),
    CHIP(13, 14),
    BUTTON(17, 14),
    /** The actions of an action sheet or alert */
    ACTION(20, 16),
    /** The header of a list's section */
    SECTION(13, 14),
    /** Field names and problems */
    SMALL(13, 12),
    CAPTION(12, 12),
    BADGE(12, 11),
    /** The number on a tab's or an icon's badge */
    COUNT(13, 11),
    /** The tab bar's labels */
    TAB(10, 12),
    /** The top bar's title */
    TITLE(17, 22),
    /** Title 2 on iOS, Headline Small on Android, e.g. the title of an empty state */
    DISPLAY(22, 24),
    /** Title 3 on iOS, Title Medium on Android in medium, as EMPHASIS there */
    TITLE_3(20, 16, Weight.REGULAR, Weight.MEDIUM),
    /** Callout on iOS, Body Medium on Android */
    CALLOUT(16, 14),
    /** Caption 2 on iOS, Label Small on Android */
    CAPTION_2(11, 11),
    /** Headline on iOS in semibold, Title Medium on Android in medium */
    EMPHASIS(17, 16, Weight.SEMIBOLD, Weight.MEDIUM),
    LARGE_TITLE(34, 28),
    /** The rows of a wheel picker */
    WHEEL(21, 24),
    /** Title 1 on iOS, Headline Large on Android, e.g. the date of the date picker dialog */
    HEADLINE(28, 32),
    /** The hour and minute of the time picker dialog */
    TIME(57, 57),
    /** The hour and minute fields of the time picker dialog */
    TIME_INPUT(45, 45);

    TextRole(int iosPx, int androidPx) {
        this(iosPx, androidPx, Weight.REGULAR, Weight.REGULAR);
    }

    TextRole(int iosPx, int androidPx, Weight iosWeight, Weight androidWeight) {
        this.iosPx = iosPx;
        this.androidPx = androidPx;
        this.iosWeight = iosWeight;
        this.androidWeight = androidWeight;
        this.styleClass = "type-" + name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Gives the node the role's style class in place of the one of another role
     */
    public static void apply(Node node, TextRole role) {
        Objects.requireNonNull(role, "role");
        var styleClass = node.getStyleClass();
        for (TextRole other : values()) {
            if (other != role) {
                styleClass.remove(other.styleClass);
            }
        }
        if (!styleClass.contains(role.styleClass)) {
            styleClass.add(role.styleClass);
        }
    }

    /**
     * A label of the text in this role, e.g. TextRole.CAPTION.label("12 modules")
     */
    public Label label(String text) {
        var label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    int basePx(MobileOs platform) {
        return switch (platform) {
            case IOS -> iosPx;
            case ANDROID -> androidPx;
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    Weight weight(MobileOs platform) {
        return switch (platform) {
            case IOS -> iosWeight;
            case ANDROID -> androidWeight;
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    /**
     * The style class "type-&lt;role&gt;", e.g. type-large-title
     */
    public String getStyleClass() {
        return styleClass;
    }

    private final int iosPx;
    private final int androidPx;
    private final Weight iosWeight;
    private final Weight androidWeight;
    private final String styleClass;

    /** The weight of the role's text as _type.scss writes it, regular leaves it to the control */
    enum Weight {
        REGULAR, MEDIUM, SEMIBOLD
    }

}
