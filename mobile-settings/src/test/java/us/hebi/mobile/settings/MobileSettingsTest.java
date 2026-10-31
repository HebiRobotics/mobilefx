package us.hebi.mobile.settings;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Florian Enner
 * @since 26 Oct 2026
 */
class MobileSettingsTest {

    @TempDir
    Path directory;

    @BeforeEach
    void useTempFile() {
        MobileSettings.desktop = new DesktopSettings(directory.resolve(MobileSettings.DESKTOP_FILE));
    }

    @AfterEach
    void forgetTempFile() {
        MobileSettings.desktop = null;
    }

    @Test
    void valuesSurviveANewProcess() {
        MobileSettings.putString("name", "Grüße = \"a\"\nb");
        MobileSettings.putBoolean("dark", true);
        MobileSettings.putInt("count", 42);
        MobileSettings.putLong("time", 1L << 40);
        MobileSettings.putDouble("gain", 0.1);

        MobileSettings.desktop = new DesktopSettings(directory.resolve(MobileSettings.DESKTOP_FILE));
        assertEquals("Grüße = \"a\"\nb", MobileSettings.getString("name", null));
        assertTrue(MobileSettings.getBoolean("dark", false));
        assertEquals(42, MobileSettings.getInt("count", 0));
        assertEquals(1L << 40, MobileSettings.getLong("time", 0));
        assertEquals(0.1, MobileSettings.getDouble("gain", 0));
        assertEquals(Set.of("name", "dark", "count", "time", "gain"), MobileSettings.getKeys());
    }

    @Test
    void anotherTypeReadsAsTheDefault() {
        MobileSettings.putString("name", "x");
        MobileSettings.putBoolean("dark", true);
        assertEquals(7, MobileSettings.getInt("name", 7));
        assertFalse(MobileSettings.getBoolean("name", false));
        assertEquals("y", MobileSettings.getString("dark", "y"));
        assertEquals(-1, MobileSettings.getLong("missing", -1));
    }

    @Test
    void intsAndLongsAreOneType() {
        MobileSettings.putInt("small", -5);
        MobileSettings.putLong("large", 1L << 40);
        assertEquals(-5, MobileSettings.getLong("small", 0));
        assertEquals(3, MobileSettings.getInt("large", 3));
    }

    @Test
    void doublesAlsoReadFromText() {
        MobileSettings.putString("gain", "2.5");
        MobileSettings.putString("name", "x");
        assertEquals(2.5, MobileSettings.getDouble("gain", 0));
        assertEquals(1.0, MobileSettings.getDouble("name", 1.0));
    }

    @Test
    void removeAndClear() {
        MobileSettings.putInt("a", 1);
        MobileSettings.putInt("b", 2);
        MobileSettings.remove("a");
        assertFalse(MobileSettings.contains("a"));
        assertTrue(MobileSettings.contains("b"));
        MobileSettings.clear();
        assertEquals(Set.of(), MobileSettings.getKeys());

        MobileSettings.desktop = new DesktopSettings(directory.resolve(MobileSettings.DESKTOP_FILE));
        assertEquals(Set.of(), MobileSettings.getKeys());
    }

    @Test
    void flushWritesTheFileNow() throws Exception {
        Path file = directory.resolve(MobileSettings.DESKTOP_FILE);
        MobileSettings.putInt("count", 42);
        Files.delete(file);
        MobileSettings.flush();

        MobileSettings.desktop = new DesktopSettings(file);
        assertEquals(42, MobileSettings.getInt("count", 0));
    }

    @Test
    void foreignLinesAreSkipped() {
        assertNull(DesktopSettings.decode("plain"));
        assertNull(DesktopSettings.decode("l:x"));
        assertEquals(12L, DesktopSettings.decode(DesktopSettings.encode(12L)));
    }

}
