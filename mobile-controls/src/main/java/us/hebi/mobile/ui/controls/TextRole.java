package us.hebi.mobile.ui.controls;

import java.util.Locale;

/**
 * The role a text plays, with its size at the platform's default text size as in the themes' _type.scss
 * (iOS Dynamic Type at Large, Material 3's sp as px). The controls give their text the role's style class
 * "type-&lt;role&gt;", which {@link FontScaleSheet} sizes for the system's text size.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
enum TextRole {

    BODY(17, 16),
    VALUE(17, 14),
    SECONDARY(15, 14),
    LABEL(15, 14),
    CHIP(13, 14),
    BUTTON(17, 14),
    ACTION(20, 16),
    SECTION(13, 14),
    SMALL(13, 12),
    CAPTION(12, 12),
    BADGE(12, 11),
    COUNT(13, 11),
    TAB(10, 12),
    TITLE(17, 22),
    DISPLAY(22, 24),
    LARGE_TITLE(34, 28),
    WHEEL(21, 24),
    HEADLINE(28, 32),
    TIME(57, 57),
    TIME_INPUT(45, 45);

    TextRole(int iosPx, int androidPx) {
        this.iosPx = iosPx;
        this.androidPx = androidPx;
        this.styleClass = "type-" + name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    int basePx(MobileOs platform) {
        return switch (platform) {
            case IOS -> iosPx;
            case ANDROID -> androidPx;
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    String styleClass() {
        return styleClass;
    }

    private final int iosPx;
    private final int androidPx;
    private final String styleClass;

}
