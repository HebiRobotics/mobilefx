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
        assertEquals(17, ios(TextRole.DAY, 53 / 17.0), 1e-9);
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

    private static double ios(TextRole role, double scale) {
        return FontScaleTables.px(MobileOs.IOS, role, scale);
    }

    private static double android(TextRole role, double scale) {
        return FontScaleTables.px(MobileOs.ANDROID, role, scale);
    }

}
