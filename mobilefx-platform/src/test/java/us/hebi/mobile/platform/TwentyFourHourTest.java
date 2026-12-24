package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The 24-hour clock follows the hour cycle in the format locale, which the hosts set. Without an hour cycle it follows
 * the short time format of the locale.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public class TwentyFourHourTest {

    @Test
    public void byTheHourCycle() {
        assertTrue(MobilePlatform.is24HourFormat(Locale.forLanguageTag("en-US-u-hc-h23")), "24-hour time on in the US");
        assertFalse(MobilePlatform.is24HourFormat(Locale.forLanguageTag("de-AT-u-hc-h12")), "24-hour time off in Austria");
        assertTrue(MobilePlatform.is24HourFormat(Locale.forLanguageTag("ja-JP-u-hc-h24")));
        assertFalse(MobilePlatform.is24HourFormat(Locale.forLanguageTag("ja-JP-u-hc-h11")));
    }

    @Test
    public void byTheLocalesTime() {
        assertFalse(MobilePlatform.is24HourFormat(Locale.US));
        assertTrue(MobilePlatform.is24HourFormat(Locale.GERMANY));
        assertTrue(MobilePlatform.is24HourFormat(Locale.CANADA_FRENCH), "HH 'h' mm");
    }

}
