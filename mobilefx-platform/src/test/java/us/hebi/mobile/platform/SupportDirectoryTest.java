package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The support directory on the desktop, a folder named after mobile.app.name in the data directory of the system
 *
 * @author Florian Enner
 * @since 31 Oct 2026
 */
public class SupportDirectoryTest {

    @Test
    public void windowsAppData() {
        assertEquals(Path.of("C:\\Users\\me\\AppData\\Roaming", "com.example.MyApp"), MobilePlatform.getDesktopSupportDirectory(
                "Windows 11", Map.of("APPDATA", "C:\\Users\\me\\AppData\\Roaming"), "C:\\Users\\me", "com.example.MyApp"));
        assertEquals(Path.of("C:\\Users\\me", "AppData", "Roaming", "com.example.MyApp"), MobilePlatform.getDesktopSupportDirectory(
                "Windows 11", Map.of(), "C:\\Users\\me", "com.example.MyApp"), "no APPDATA");
    }

    @Test
    public void macApplicationSupport() {
        assertEquals(Path.of("/Users/me", "Library", "Application Support", "com.example.MyApp"),
                MobilePlatform.getDesktopSupportDirectory("Mac OS X", Map.of(), "/Users/me", "com.example.MyApp"));
    }

    @Test
    public void linuxData() {
        assertEquals(Path.of("/home/me/.xdg", "com.example.MyApp"), MobilePlatform.getDesktopSupportDirectory(
                "Linux", Map.of("XDG_DATA_HOME", "/home/me/.xdg"), "/home/me", "com.example.MyApp"));
        assertEquals(Path.of("/home/me", ".local", "share", "com.example.MyApp"),
                MobilePlatform.getDesktopSupportDirectory("Linux", Map.of(), "/home/me", "com.example.MyApp"), "no XDG_DATA_HOME");
        assertEquals(Path.of("/home/me", ".local", "share", "com.example.MyApp"), MobilePlatform.getDesktopSupportDirectory(
                "Linux", Map.of("XDG_DATA_HOME", "xdg"), "/home/me", "com.example.MyApp"), "a relative XDG_DATA_HOME");
    }

}
