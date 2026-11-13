package us.hebi.mobilefx.host;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The appearance comes back on the next start
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class PersistAppearanceTest {

    @AfterEach
    public void reset() {
        MobileTheme.setAppearance(Appearance.SYSTEM);
    }

    @Test
    public void changeIsRestoredOnTheNextStart() {
        Map<String, String> saved = new HashMap<>();
        MobileFx.persistAppearance(saved::getOrDefault, saved::put);
        MobileTheme.setAppearance(Appearance.DARK);
        assertEquals("DARK", saved.get(MobileFx.APPEARANCE_KEY));

        Map<String, String> nextStart = new HashMap<>(saved);
        MobileTheme.setAppearance(Appearance.LIGHT);
        MobileFx.persistAppearance(nextStart::getOrDefault, nextStart::put);
        assertEquals(Appearance.DARK, MobileTheme.getAppearance());
    }

    @Test
    public void unknownValueKeepsTheAppearance() {
        Map<String, String> saved = new HashMap<>(Map.of(MobileFx.APPEARANCE_KEY, "SEPIA"));
        MobileFx.persistAppearance(saved::getOrDefault, saved::put);
        assertEquals(Appearance.SYSTEM, MobileTheme.getAppearance());
    }

}
