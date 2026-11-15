package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.Label;

import java.util.Locale;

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
    /** Subheadline on iOS, Body Medium on Android, e.g. the subtitle of a list item */
    SECONDARY(15, 14),
    /** A list item's value, Body on iOS as UIKit's value cell, Body Medium on Android */
    VALUE(17, 14),
    /** Flat buttons and swipe actions */
    LABEL(15, 14),
    CHIP(13, 14),
    /** The segments of a segmented control */
    SEGMENT(13, 14),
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
    /** The title of a dialog, sheet or side sheet */
    TITLE(17, 22),
    /** The top bar's title, capped on iOS as UINavigationBar's */
    BAR_TITLE(17, 22),
    /** The top bar's text buttons, capped on iOS as UINavigationBar's */
    BAR_BUTTON(17, 14),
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
    /** A day of the calendar, fixed in its cell on iOS */
    DAY(17, 16),
    /** The weekday names above the calendar's days, fixed on iOS */
    WEEKDAY(13, 16),
    /** The month and year above the calendar, capped on iOS at AX1 */
    MONTH(17, 14),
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
     * Gives the node this role's style class in place of the one of another role, e.g. TextRole.CAPTION.apply(sender)
     */
    public void apply(Node node) {
        var classes = node.getStyleClass();
        for (TextRole other : values()) {
            if (other != this) {
                classes.remove(other.styleClass);
            }
        }
        if (!classes.contains(styleClass)) {
            classes.add(styleClass);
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
