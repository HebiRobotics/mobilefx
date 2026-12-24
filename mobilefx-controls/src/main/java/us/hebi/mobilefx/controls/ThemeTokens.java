package us.hebi.mobilefx.controls;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The color tokens and -mobile- properties of the themes that an app may read or set, the ones docs/css-reference.md
 * lists. The others belong to the controls that declare them and may change.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public final class ThemeTokens {

    /**
     * Material 3's color roles that both themes define, and the press overlay of the controls
     */
    public static final List<String> ROLES = List.of(
            "-color-surface",
            "-color-on-surface",
            "-color-on-surface-variant",
            "-color-surface-container-low",
            "-color-surface-container",
            "-color-surface-container-high",
            "-color-surface-container-highest",
            "-color-outline",
            "-color-outline-variant",
            "-color-primary",
            "-color-on-primary",
            "-color-primary-container",
            "-color-on-primary-container",
            "-color-secondary-container",
            "-color-on-secondary-container",
            "-color-inverse-surface",
            "-color-inverse-on-surface",
            "-color-inverse-primary",
            "-color-error",
            "-color-on-error",
            "-color-success",
            "-color-on-success",
            "-color-warning",
            "-color-on-warning",
            "-color-scrim",
            "-color-shadow",
            "-color-pressed");

    /**
     * The colors iOS has for a control that no role carries. On Android they are roles.
     */
    public static final List<String> PLATFORM_COLORS = List.of(
            "-color-list-grouped-background",
            "-color-list-cell",
            "-color-list-cell-selected",
            "-color-card-elevated",
            "-color-hyperlink-text",
            "-color-text-field-border",
            "-color-text-field-placeholder",
            "-color-switch-on",
            "-color-switch-track",
            "-color-slider-track",
            "-color-menu-separator");

    /**
     * The named hues for content colored by category, the system tints on iOS
     */
    public static final List<String> TINTS = List.of(
            "-color-tint-red",
            "-color-tint-orange",
            "-color-tint-yellow",
            "-color-tint-green",
            "-color-tint-mint",
            "-color-tint-teal",
            "-color-tint-cyan",
            "-color-tint-blue",
            "-color-tint-indigo",
            "-color-tint-purple",
            "-color-tint-pink",
            "-color-tint-brown",
            "-color-tint-gray");

    /**
     * The fill and initials of an {@link Avatar}, declared on the avatar rather than the root
     */
    public static final List<String> AVATAR_COLORS = List.of(
            "-color-avatar-bg",
            "-color-avatar-fg");

    public static final List<String> PROPERTIES = List.of(
            "-mobile-motion",
            "-mobile-motion-scheme",
            "-mobile-sizing-strategy",
            "-mobile-tab-mode",
            "-mobile-tab-indicator",
            "-mobile-weekday-style",
            "-mobile-shimmer",
            "-mobile-tooltips",
            "-mobile-handles-cross",
            "-mobile-reveal-last-typed",
            "-mobile-reveal-over-selection",
            "-mobile-group-titles",
            "-mobile-color-by-name",
            "-mobile-segment-checkmark",
            "-mobile-snackbar-side");

    // what each of PROPERTIES does, one line for docs/css-reference.md
    static final Map<String, String> PROPERTY_DESCRIPTIONS = Map.ofEntries(
            Map.entry("-mobile-motion", "How the controls and the shell move: with the springs of UIKit, or like Material 3"),
            Map.entry("-mobile-motion-scheme", "The motion scheme on Android. `standard` and `expressive` are the schemes of "
                    + "Compose Material 3, and `views` has the durations and curves of the older Material Components. "
                    + "The theme sets it from `MobileTheme.androidMotionProperty()`, and iOS ignores it"),
            Map.entry("-mobile-sizing-strategy", "Whether the closed box is as wide as the selected value, like the pop-up button in UIKit, "
                    + "or as wide as the widest item, like Spinner on Android"),
            Map.entry("-mobile-tab-mode", "Whether the tabs share the width of the header, like fixed tabs in Material, "
                    + "or are in a scrolling row where each tab is as wide as the label"),
            Map.entry("-mobile-tab-indicator", "What the indicator covers: the label (Material 3 primary tabs), "
                    + "the whole tab (iOS segmented control), or a line under the whole tab (Material 3 secondary tabs)"),
            Map.entry("-mobile-weekday-style", "How the days of the week are labeled, UICalendarView's \"MON\" "
                    + "(`short-standalone`) or Material's \"M\" (`narrow-standalone`)"),
            Map.entry("-mobile-shimmer", "Whether a highlight sweeps over the placeholders while loading, never under reduced motion"),
            Map.entry("-mobile-tooltips", "Whether a long press shows the tooltip of a node below the root"),
            Map.entry("-mobile-color-by-name", "Whether an avatar takes one of the theme's eight tones by its name "
                    + "instead of the platform's tint"),
            Map.entry("-mobile-handles-cross", "Whether a dragged selection handle goes past the other one. "
                    + "False stops it one character before the other handle, as Android's EditText does"),
            Map.entry("-mobile-reveal-last-typed", "Whether a password field shows its last typed character for 1.5 s "
                    + "while the system's Show passwords is on, as Android's and iOS's fields do"),
            Map.entry("-mobile-reveal-over-selection", "Whether a password field also shows a character typed over a selection. "
                    + "False shows only dots, like on iOS"),
            Map.entry("-mobile-group-titles", "Whether the menu shows the titles of the groups. "
                    + "False hides the titles and only separates the groups with a line, like menus in Material"),
            Map.entry("-mobile-segment-checkmark", "Whether the segmented control on Android shows a checkmark before the selected label. "
                    + "False leaves out the checkmark and its space with any motion scheme, like a SegmentedButton with an empty icon in Compose"),
            Map.entry("-mobile-snackbar-side", "The edge where a snackbar shows up: the bottom like in Material, or the top like a banner on iOS. "
                    + "`top` keeps the bottom free for other controls, such as the ones of a game"));

    // the root's other tokens and the other properties, so that CssReferenceTest can tell a new one apart
    static final Set<String> INTERNAL_ROOT_COLORS = Set.of(
            "-color-tint-1", "-color-tint-2", "-color-tint-3", "-color-tint-4",
            "-color-tint-5", "-color-tint-6", "-color-tint-7", "-color-tint-8",
            "-color-alert-field-bg", "-color-alert-field-bg-pressed", "-color-alert-field-line",
            "-color-alert-message", "-color-alert-preferred-bg", "-color-alert-preferred-bg-pressed",
            "-color-alert-destructive-fg", "-color-alert-action-fg-disabled",
            "-color-avatar-1", "-color-avatar-2", "-color-avatar-3", "-color-avatar-4",
            "-color-avatar-5", "-color-avatar-6", "-color-avatar-7", "-color-avatar-8",
            "-color-avatar-1-fg", "-color-avatar-2-fg", "-color-avatar-3-fg", "-color-avatar-4-fg",
            "-color-avatar-5-fg", "-color-avatar-6-fg", "-color-avatar-7-fg", "-color-avatar-8-fg",
            "-color-button-disabled", "-color-button-fg-disabled",
            "-color-button-tonal-disabled", "-color-button-tonal-fg-disabled", "-color-button-outline-disabled",
            "-color-content-disabled", "-color-container-disabled", "-color-content-disabled-opaque",
            "-color-container-disabled-opaque", "-color-switch-track-disabled", "-color-icon-button-outline-disabled",
            "-color-filled-field-indicator-disabled", "-color-calendar-selected-disabled",
            "-color-calendar-selected-fg-disabled", "-color-calendar-today", "-color-calendar-day-pressed",
            "-color-content-disabled-variant", "-color-text-field-disabled", "-color-text-field-border-disabled",
            "-color-photo-bar-bg",
            "-color-edge-fade",
            "-color-edge-fade-grouped",
            "-color-joystick-fill",
            "-color-list-item-mark",
            "-color-button-gray-fill", "-color-button-gray-fill-pressed", "-color-button-gray-fg-pressed",
            "-color-button-primary-pressed", "-color-button-on-primary-pressed",
            "-color-button-primary-container-pressed", "-color-button-on-primary-container-pressed",
            "-color-button-success-pressed", "-color-button-on-success-pressed",
            "-color-button-error-pressed", "-color-button-on-error-pressed", "-color-hyperlink-text-pressed",
            "-color-segment-fg-pressed",
            "-color-sheet-header-line",
            "-color-joystick-fill-active", "-color-map-fill", "-color-pressed-primary", "-color-pressed-black",
            "-color-surface-container-lowest",
            "-color-sidebar", "-color-sidebar-selected", "-color-sidebar-button", "-color-sidebar-button-rim",
            "-color-on-secondary",
            "-color-rich-tooltip-bg",
            "-color-rich-tooltip-rim",
            "-color-segment-border-disabled",
            "-color-segment-fg-disabled",
            "-color-selection-control-inside",
            "-color-secondary",
            "-color-stepper-fg-disabled",
            "-color-tab-label-selected",
            "-color-tab-top-bar", "-color-tab-top-bar-rim", "-color-tab-top-bar-shadow", "-color-tab-top-selected",
            "-color-tag-error",
            "-color-tag-error-fg",
            "-color-tag-ok",
            "-color-tag-ok-fg",
            "-color-tag-warning",
            "-color-tag-warning-fg",
            "-color-tertiary", "-color-on-tertiary", "-color-tertiary-container", "-color-on-tertiary-container",
            "-color-text-menu-bg",
            "-color-text-menu-hairline",
            "-color-text-menu-pressed");

    static final Set<String> INTERNAL_PROPERTIES = Set.of(
            "-mobile-action-gap",
            "-mobile-chevron-rotate",
            "-mobile-chevron-rotate-expanded",
            "-mobile-content-gap",
            "-mobile-edge-dot-scale",
            "-mobile-group-capsules",
            "-mobile-image-radius",
            "-mobile-item-opacity",
            "-mobile-item-spacing",
            "-mobile-label-float-x",
            "-mobile-label-overhang",
            "-mobile-line-inset",
            "-mobile-line-radius",
            "-mobile-max-dots",
            "-mobile-page-spacing",
            "-mobile-placeholder-fill",
            "-mobile-row-toggles",
            "-mobile-selected-scale",
            "-mobile-shimmer-color",
            "-mobile-shimmer-opacity",
            "-mobile-shimmer-width",
            "-mobile-small-item-width",
            "-mobile-tab-scrollable-min-width",
            "-mobile-tab-scrollable-padding",
            "-mobile-tap-to-value",
            "-mobile-three-line-height",
            "-mobile-track-gap",
            "-mobile-trailing-marks",
            "-mobile-value-gap",
            "-mobile-value-stacks",
            "-mobile-week-rows",
            "-mobile-year-picker");

    // the properties of views in other modules, documented on the view, as this module cannot see their CssMetaData
    static final Set<String> VIEW_PROPERTIES = Set.of(
            "-mobile-page-fill");

    private ThemeTokens() {
    }

}
