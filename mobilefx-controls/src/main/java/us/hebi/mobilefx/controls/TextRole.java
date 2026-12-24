package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.Label;

import java.util.Locale;

/**
 * The role a text plays, with its size at the platform's default text size as in the themes' _type.scss
 * (iOS Dynamic Type at Large, Material 3's sp as px). The controls give their text the role's style class
 * "type-&lt;role&gt;", which {@link FontScaleStylesheet} sizes for the system's text size. The class sets the size, and
 * the weight of a role that is not regular. The color and other weights come from the control's own rules. The first
 * fourteen are the platforms' text styles. The others are the text of one kind of control. For some of those iOS
 * fixes or caps the size, as UIKit's control does.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public enum TextRole {

    /** Large Title on iOS, Headline Medium on Android, used for the large top bar's title on iOS and the medium one's on Android */
    LARGE_TITLE(34, 28),
    /** Title 1 on iOS, Headline Large on Android, used for the date of the date picker dialog */
    TITLE_1(28, 32),
    /** Title 2 on iOS, Headline Small on Android, used for the title of an empty state */
    TITLE_2(22, 24),
    /** Title 3 on iOS, Title Medium on Android in medium, as HEADLINE there */
    TITLE_3(20, 16, Weight.REGULAR, Weight.MEDIUM),
    /** Headline on iOS in semibold, Title Medium on Android in medium */
    HEADLINE(17, 16, Weight.SEMIBOLD, Weight.MEDIUM),
    /** Subheadline on iOS, Body Medium on Android, used for the subtitle of a list item */
    SUBHEADLINE(15, 14),
    /** Body on iOS, Body Large on Android, used for running text */
    BODY(17, 16),
    /** Callout on iOS, Body Medium on Android */
    CALLOUT(16, 14),
    /** Footnote on iOS, Body Small on Android, used for field names and problems */
    FOOTNOTE(13, 12),
    /** Caption 1 on iOS, Body Small on Android */
    CAPTION_1(12, 12),
    /** Caption 2 on iOS, Label Small on Android in medium */
    CAPTION_2(11, 11, Weight.REGULAR, Weight.MEDIUM),
    /** Headline on iOS, Title Large on Android, used for the title of a dialog, sheet or side sheet */
    TITLE_LARGE(17, 22),
    /** Footnote on iOS, Title Small on Android in medium, used for the header of a list's section */
    TITLE_SMALL(13, 14, Weight.REGULAR, Weight.MEDIUM),
    /** Subheadline on iOS, Label Large on Android in medium, used for flat buttons and swipe actions */
    LABEL_LARGE(15, 14, Weight.REGULAR, Weight.MEDIUM),
    // the text of one kind of control, sized as that control's on each platform
    /** Body on iOS as UIKit's value cell, Body Medium on Android, used for a list item's value */
    VALUE(17, 14),
    /** Body on iOS as UIButton's, Label Large on Android, used for a button */
    BUTTON(17, 14),
    /** Footnote on iOS, Label Large on Android in medium, used for a chip */
    CHIP(13, 14, Weight.REGULAR, Weight.MEDIUM),
    /** Caption 1 on iOS, Label Small on Android, used for a badge */
    BADGE(12, 11),
    /** Title 3 on iOS, Body Large on Android, used for the actions of an action sheet or alert */
    ACTION(20, 16),
    /** Headline on iOS capped at 21 px as UINavigationBar's, Title Large on Android, used for the top bar's title */
    BAR_TITLE(17, 22),
    /** Body on iOS capped at 21 px as UINavigationBar's, Label Large on Android, used for the top bar's text buttons */
    BAR_BUTTON(17, 14),
    /** Subheadline on iOS capped at 19 px as UINavigationBar's over a subtitle, Title Large on Android, used for the top bar's title over its subtitle */
    BAR_SUBTITLED_TITLE(15, 22),
    /** Caption 1 on iOS capped at 16 px as UINavigationBar's, Label Medium on Android in medium, used for the top bar's subtitle */
    BAR_SUBTITLE(12, 12, Weight.REGULAR, Weight.MEDIUM),
    /** Large Title on iOS, Display Small on Android, used for the large top bar's title on Android */
    BAR_LARGE_TITLE(34, 36),
    /** Body on iOS capped at AX1's 28 px, Label Large on Android, used for the calendar's month and year */
    MONTH(17, 14),
    /** 13 px on iOS, fixed as UISegmentedControl's, Label Large on Android in medium, used for a segmented control */
    SEGMENT(13, 14, Weight.REGULAR, Weight.MEDIUM),
    /** 15 px on iOS, fixed as the segmented control in a UIToolbar, Label Large on Android in medium as SEGMENT */
    TOOLBAR_SEGMENT(15, 14, Weight.REGULAR, Weight.MEDIUM),
    /** 10 px on iOS, fixed as UITabBar's, Label Medium on Android, used for the tab bar's labels */
    TAB(10, 12),
    /** 12 px on iOS, fixed as UITabBarItem's badge, Label Small on Android, used for the number on a tab's or an icon's badge */
    COUNT(12, 11),
    /** 21 px on iOS, fixed as UIPickerView's, Headline Small on Android, used for the rows of a wheel picker */
    WHEEL(21, 24),
    /** 20 px on iOS, fixed as UIDatePicker's, Body Large on Android, used for a day of the calendar */
    DAY(20, 16),
    /** Footnote on iOS, fixed, Body Large on Android, used for the weekday names above the calendar's days */
    WEEKDAY(13, 16),
    /** 57 px on iOS, fixed, Display Large on Android, used for the time picker dialog's hour and minute */
    TIME(57, 57),
    /** 45 px on iOS, fixed, Display Medium on Android, used for the time picker dialog's text fields */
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
     * Gives the node this role's style class in place of the one of another role, such as
     * TextRole.CAPTION_1.apply(sender)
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
     * A label of the text in this role, such as TextRole.CAPTION_1.label("12 modules")
     */
    public Label createLabel(String text) {
        var label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    int getBasePx(MobileOs platform) {
        return switch (platform) {
            case IOS -> iosPx;
            case ANDROID -> androidPx;
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    Weight getWeight(MobileOs platform) {
        return switch (platform) {
            case IOS -> iosWeight;
            case ANDROID -> androidWeight;
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    /**
     * The style class "type-&lt;role&gt;", such as type-large-title
     */
    public String getStyleClass() {
        return styleClass;
    }

    private final int iosPx;
    private final int androidPx;
    private final Weight iosWeight;
    private final Weight androidWeight;
    private final String styleClass;

    /** The weight of the role's text as written in _type.scss. Regular leaves it to the control. */
    enum Weight {
        REGULAR, MEDIUM, SEMIBOLD
    }

}
