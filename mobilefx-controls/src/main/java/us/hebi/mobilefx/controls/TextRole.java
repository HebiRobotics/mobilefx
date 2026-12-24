package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.Label;

import java.util.Locale;

/**
 * The purpose of a text, such as a title or a caption, which determines the font size and weight. The numbers are the
 * sizes at the default text size of the platform, the same as in _type.scss of the themes. They match Dynamic Type at
 * Large on iOS, and the type scale of Material 3 on Android with sp as px.
 * <p>
 * A role is applied as the style class "type-&lt;role&gt;", which the controls also use for their texts.
 * {@link FontScaleStylesheet} adjusts the sizes to the text size setting of the system. The style class sets the size,
 * and also the weight if a role is not regular. The color and other weights come from the styles of the control.
 * <p>
 * The first fourteen roles are the text styles of the platforms. The remaining roles are for the text of one kind of
 * control. On iOS some of them have a fixed or a maximum size, like the same control in UIKit.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public enum TextRole {

    /**
     * Large Title on iOS, Headline Medium on Android. Used for the title of the large top bar on iOS and of the medium
     * top bar on Android.
     */
    LARGE_TITLE(34, 28),
    /** Title 1 on iOS, Headline Large on Android. Used for the date in the date picker dialog. */
    TITLE_1(28, 32),
    /** Title 2 on iOS, Headline Small on Android. Used for the title of an empty state. */
    TITLE_2(22, 24),
    /** Title 3 on iOS, Title Medium on Android in medium, which is the same as HEADLINE on Android */
    TITLE_3(20, 16, Weight.REGULAR, Weight.MEDIUM),
    /** Headline on iOS in semibold, Title Medium on Android in medium */
    HEADLINE(17, 16, Weight.SEMIBOLD, Weight.MEDIUM),
    /** Subheadline on iOS, Body Medium on Android. Used for the subtitle of a list item. */
    SUBHEADLINE(15, 14),
    /** Body on iOS, Body Large on Android. Used for running text. */
    BODY(17, 16),
    /** Callout on iOS, Body Medium on Android */
    CALLOUT(16, 14),
    /** Footnote on iOS, Body Small on Android. Used for field names and problems. */
    FOOTNOTE(13, 12),
    /** Caption 1 on iOS, Body Small on Android */
    CAPTION_1(12, 12),
    /** Caption 2 on iOS, Label Small on Android in medium */
    CAPTION_2(11, 11, Weight.REGULAR, Weight.MEDIUM),
    /** Headline on iOS, Title Large on Android. Used for the title of a dialog, a sheet, or a side sheet. */
    TITLE_LARGE(17, 22),
    /** Footnote on iOS, Title Small on Android in medium. Used for the header of a list section. */
    TITLE_SMALL(13, 14, Weight.REGULAR, Weight.MEDIUM),
    /** Subheadline on iOS, Label Large on Android in medium. Used for flat buttons and swipe actions. */
    LABEL_LARGE(15, 14, Weight.REGULAR, Weight.MEDIUM),
    // the text of one kind of control, with the size of that control on each platform
    /** Body on iOS like the value cell in UIKit, Body Medium on Android. Used for the value of a list item. */
    VALUE(17, 14),
    /** Body on iOS like UIButton, Label Large on Android. Used for buttons. */
    BUTTON(17, 14),
    /** Footnote on iOS, Label Large on Android in medium. Used for chips. */
    CHIP(13, 14, Weight.REGULAR, Weight.MEDIUM),
    /** Caption 1 on iOS, Label Small on Android. Used for badges. */
    BADGE(12, 11),
    /** Title 3 on iOS, Body Large on Android. Used for the actions of an action sheet or alert. */
    ACTION(20, 16),
    /**
     * Headline on iOS with at most 21 px like UINavigationBar, Title Large on Android. Used for the title of the top
     * bar.
     */
    BAR_TITLE(17, 22),
    /**
     * Body on iOS with at most 21 px like UINavigationBar, Label Large on Android. Used for the text buttons of the top
     * bar.
     */
    BAR_BUTTON(17, 14),
    /**
     * Subheadline on iOS with at most 19 px like UINavigationBar, Title Large on Android. Used for the title of a top
     * bar that also has a subtitle.
     */
    BAR_SUBTITLED_TITLE(15, 22),
    /**
     * Caption 1 on iOS with at most 16 px like UINavigationBar, Label Medium on Android in medium. Used for the
     * subtitle of the top bar.
     */
    BAR_SUBTITLE(12, 12, Weight.REGULAR, Weight.MEDIUM),
    /** Large Title on iOS, Display Small on Android. Used for the title of the large top bar on Android. */
    BAR_LARGE_TITLE(34, 36),
    /**
     * Body on iOS with at most 28 px (the size at AX1), Label Large on Android. Used for the month and year of the
     * calendar.
     */
    MONTH(17, 14),
    /** Fixed 13 px on iOS like UISegmentedControl, Label Large on Android in medium. Used for segmented controls. */
    SEGMENT(13, 14, Weight.REGULAR, Weight.MEDIUM),
    /** Fixed 15 px on iOS like a segmented control in a UIToolbar, Label Large on Android in medium like SEGMENT */
    TOOLBAR_SEGMENT(15, 14, Weight.REGULAR, Weight.MEDIUM),
    /** Fixed 10 px on iOS like UITabBar, Label Medium on Android. Used for the labels of the tab bar. */
    TAB(10, 12),
    /**
     * Fixed 12 px on iOS like the badge of UITabBarItem, Label Small on Android. Used for the number in the badge of a
     * tab or an icon.
     */
    COUNT(12, 11),
    /** Fixed 21 px on iOS like UIPickerView, Headline Small on Android. Used for the rows of a wheel picker. */
    WHEEL(21, 24),
    /** Fixed 20 px on iOS like UIDatePicker, Body Large on Android. Used for the days of the calendar. */
    DAY(20, 16),
    /**
     * Footnote on iOS with a fixed size, Body Large on Android. Used for the weekday names above the days of the
     * calendar.
     */
    WEEKDAY(13, 16),
    /** Fixed 57 px on iOS, Display Large on Android. Used for the hour and minute of the time picker dialog. */
    TIME(57, 57),
    /** Fixed 45 px on iOS, Display Medium on Android. Used for the text fields of the time picker dialog. */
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
     * Adds the style class of this role to the node and removes the style classes of other roles, e.g., with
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
     * Creates a label with the text in this role, e.g., with TextRole.CAPTION_1.label("12 modules")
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

    /** The font weight that the role sets in _type.scss. REGULAR leaves the weight to the control. */
    enum Weight {
        REGULAR, MEDIUM, SEMIBOLD
    }

}
