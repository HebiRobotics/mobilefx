package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The desktop's support directory: the system's config directory named after the main class
 *
 * @author Florian Enner
 * @since 31 Oct 2026
 */
public class SupportDirectoryTest {

    @Test
    public void windowsAppData() {
        assertEquals(Path.of("C:\\Users\\me\\AppData\\Roaming", "com.example.MyApp"), MobilePlatform.desktopSupportDirectory(
                "Windows 11", Map.of("APPDATA", "C:\\Users\\me\\AppData\\Roaming"), "C:\\Users\\me", "com.example.MyApp"));
        assertEquals(Path.of("C:\\Users\\me", "AppData", "Roaming", "com.example.MyApp"), MobilePlatform.desktopSupportDirectory(
                "Windows 11", Map.of(), "C:\\Users\\me", "com.example.MyApp"), "no APPDATA");
    }

    @Test
    public void macApplicationSupport() {
        assertEquals(Path.of("/Users/me", "Library", "Application Support", "com.example.MyApp"),
                MobilePlatform.desktopSupportDirectory("Mac OS X", Map.of(), "/Users/me", "com.example.MyApp"));
    }

    @Test
    public void linuxConfig() {
        assertEquals(Path.of("/home/me/.xdg", "com.example.MyApp"), MobilePlatform.desktopSupportDirectory(
                "Linux", Map.of("XDG_CONFIG_HOME", "/home/me/.xdg"), "/home/me", "com.example.MyApp"));
        assertEquals(Path.of("/home/me", ".config", "com.example.MyApp"),
                MobilePlatform.desktopSupportDirectory("Linux", Map.of(), "/home/me", "com.example.MyApp"), "no XDG_CONFIG_HOME");
        assertEquals(Path.of("/home/me", ".config", "com.example.MyApp"), MobilePlatform.desktopSupportDirectory(
                "Linux", Map.of("XDG_CONFIG_HOME", "xdg"), "/home/me", "com.example.MyApp"), "a relative XDG_CONFIG_HOME");
    }

    @Test
    public void mainClassOfTheCommand() {
        assertEquals("com.example.MyApp", MobilePlatform.desktopMainClass("com.example.MyApp --verbose", List.of()));
        assertEquals("com.example.MyApp", MobilePlatform.desktopMainClass("my.module/com.example.MyApp", List.of()), "-m module/class");
    }

    @Test
    public void mainClassOfTheJarsManifest(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("my app-1.2.0.jar");
        writeJar(jar, "com.example.MyApp");
        assertEquals("com.example.MyApp", MobilePlatform.desktopMainClass(jar + " --verbose", List.of()), "a path with a space, with arguments");
        assertNull(MobilePlatform.desktopMainClass(dir.resolve("missing.jar").toString(), List.of()));
    }

    @Test
    public void mainClassOfExecJava() {
        String maven = "org.codehaus.plexus.classworlds.launcher.Launcher -q compile exec:java";
        Thread main = new Thread(new ThreadGroup("com.example.MyApp"), () -> { }, "com.example.MyApp.main()");
        Thread other = new Thread(new ThreadGroup("com.example.MyApp"), () -> { }, "JavaFX Application Thread");
        assertEquals("com.example.MyApp", MobilePlatform.desktopMainClass(maven, List.of(other, main)));
        assertNull(MobilePlatform.desktopMainClass(maven, List.of(other)), "not under exec:java");
    }

    @Test
    public void noneWithoutCommand() {
        assertNull(MobilePlatform.desktopMainClass("", List.of()));
    }

    private static void writeJar(Path jar, String mainClass) throws Exception {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, mainClass);
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream ignored = new JarOutputStream(out, manifest)) {
        }
    }

}
