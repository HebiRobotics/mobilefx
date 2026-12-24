package us.hebi.mobilefx.controls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The roles' sizes against Apple's Dynamic Type table at exact categories and Compose's nonlinear tables
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public class FontScaleTablesTest {

    @Test
    public void iosAtExactCategories() {
        assertEquals(23, ios(TextRole.BODY, 23 / 17.0), 1e-9);
        assertEquals(53, ios(TextRole.BODY, 53 / 17.0), 1e-9);
        assertEquals(17, ios(TextRole.BODY, 1.0), 1e-9);
        assertEquals(60, ios(TextRole.LARGE_TITLE, 53 / 17.0), 1e-9);
        assertEquals(19, ios(TextRole.TITLE_SMALL, 23 / 17.0), 1e-9);
        assertEquals(13, ios(TextRole.SEGMENT, 53 / 17.0), 1e-9);
        assertEquals(53, ios(TextRole.TITLE_LARGE, 53 / 17.0), 1e-9);
        assertEquals(23, ios(TextRole.TITLE_LARGE, 23 / 17.0), 1e-9);
    }

    @Test
    public void iosBarTitleCapsAndTabStaysFixed() {
        assertEquals(21, ios(TextRole.BAR_TITLE, 53 / 17.0), 1e-9);
        assertEquals(10, ios(TextRole.TAB, 53 / 17.0), 1e-9);
    }

    @Test
    public void iosBarButtonCapsAsTheBarTitle() {
        assertEquals(21, ios(TextRole.BAR_BUTTON, 23 / 17.0), 1e-9);
        assertEquals(17, ios(TextRole.BAR_BUTTON, 1.0), 1e-9);
        assertEquals(android(TextRole.BUTTON, 2.0), android(TextRole.BAR_BUTTON, 2.0), 1e-9);
    }

    // a title above a subtitle and the subtitle stop growing at their XXL sizes, like the title of the bar
    @Test
    public void iosBarSubtitleCapsAsTheBarTitle() {
        assertEquals(15, ios(TextRole.BAR_SUBTITLED_TITLE, 1.0), 1e-9);
        assertEquals(19, ios(TextRole.BAR_SUBTITLED_TITLE, 23 / 17.0), 1e-9);
        assertEquals(19, ios(TextRole.BAR_SUBTITLED_TITLE, 53 / 17.0), 1e-9);
        assertEquals(12, ios(TextRole.BAR_SUBTITLE, 1.0), 1e-9);
        assertEquals(16, ios(TextRole.BAR_SUBTITLE, 53 / 17.0), 1e-9);
        assertEquals(android(TextRole.BAR_TITLE, 2.0), android(TextRole.BAR_SUBTITLED_TITLE, 2.0), 1e-9);
        assertEquals(android(TextRole.CAPTION_1, 2.0), android(TextRole.BAR_SUBTITLE, 2.0), 1e-9);
    }

    @Test
    public void androidFollowsComposeTables() {
        assertEquals(28.0, android(TextRole.BODY, 2.0), 1e-9);
        assertEquals(37.33, android(TextRole.LARGE_TITLE, 2.0), 0.01);
        assertEquals(18.8, android(TextRole.SUBHEADLINE, 1.3), 1e-9);
        assertEquals(16, android(TextRole.BODY, 1.0), 1e-9);
        assertEquals(24, android(TextRole.TAB, 2.0), 1e-9);
        assertEquals(26, android(TextRole.SEGMENT, 2.0), 1e-9);
    }

    @Test
    public void iosCalendarDaysStayFixed() {
        assertEquals(20, ios(TextRole.DAY, 53 / 17.0), 1e-9);
        assertEquals(13, ios(TextRole.WEEKDAY, 53 / 17.0), 1e-9);
        assertEquals(28, android(TextRole.DAY, 2.0), 1e-9);
    }

    @Test
    public void iosCalendarMonthCapsAtAx1() {
        assertEquals(28, ios(TextRole.MONTH, 28 / 17.0), 1e-9);
        assertEquals(28, ios(TextRole.MONTH, 53 / 17.0), 1e-9);
        assertEquals(23, ios(TextRole.MONTH, 23 / 17.0), 1e-9);
    }

    @Test
    public void androidIsLinearBelowCurves() {
        assertEquals(16 * 1.02, android(TextRole.BODY, 1.02), 1e-9);
    }

    @Test
    public void androidIsLinearAboveCurves() {
        assertEquals(40, android(TextRole.BODY, 2.5), 1e-9);
    }

    @Test
    public void androidBlendsBetweenTables() {
        assertEquals(17.4, android(TextRole.BODY, 1.1), 1e-9);
        assertEquals(21.6, android(TextRole.BODY, 1.4), 1e-9);
    }

    @Test
    public void iosBlendsBetweenCategories() {
        assertEquals(35, ios(TextRole.LARGE_TITLE, 18 / 17.0), 1e-9);
        assertEquals(12.5, ios(TextRole.TITLE_SMALL, 16.5 / 17.0), 1e-9);
    }

    @Test
    public void iosClampsBelowXSmall() {
        assertEquals(14, ios(TextRole.BODY, 0.5), 1e-9);
        assertEquals(31, ios(TextRole.LARGE_TITLE, 0.5), 1e-9);
        assertEquals(12, ios(TextRole.FOOTNOTE, 0.5), 1e-9);
    }

    @Test
    public void iosBaseIsTheStylesLargeSize() {
        for (var role : TextRole.values()) {
            var style = switch (role) {
                case BODY, VALUE, BUTTON, BAR_BUTTON, MONTH -> FontScaleTables.IosStyle.BODY;
                case SUBHEADLINE, LABEL_LARGE, BAR_SUBTITLED_TITLE -> FontScaleTables.IosStyle.SUBHEADLINE;
                case CHIP, TITLE_SMALL, FOOTNOTE -> FontScaleTables.IosStyle.FOOTNOTE;
                case CAPTION_1, BADGE, BAR_SUBTITLE -> FontScaleTables.IosStyle.CAPTION_1;
                case CAPTION_2 -> FontScaleTables.IosStyle.CAPTION_2;
                case CALLOUT -> FontScaleTables.IosStyle.CALLOUT;
                case HEADLINE, TITLE_LARGE, BAR_TITLE -> FontScaleTables.IosStyle.HEADLINE;
                case TITLE_3, ACTION -> FontScaleTables.IosStyle.TITLE_3;
                case TITLE_2 -> FontScaleTables.IosStyle.TITLE_2;
                case TITLE_1 -> FontScaleTables.IosStyle.TITLE_1;
                case LARGE_TITLE, BAR_LARGE_TITLE -> FontScaleTables.IosStyle.LARGE_TITLE;
                case TAB, COUNT, WHEEL, DAY, WEEKDAY, TIME, TIME_INPUT, SEGMENT, TOOLBAR_SEGMENT -> null;
            };
            if (style != null) {
                assertEquals(style.computePointSize(1.0), role.getBasePx(MobileOs.IOS), 1e-9, role.name());
            }
        }
    }

    private static double ios(TextRole role, double scale) {
        return FontScaleTables.computeFontSize(MobileOs.IOS, role, scale);
    }

    private static double android(TextRole role, double scale) {
        return FontScaleTables.computeFontSize(MobileOs.ANDROID, role, scale);
    }

}
