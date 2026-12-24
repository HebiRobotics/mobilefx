package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The app version on the desktop. It comes from the manifest of the jar or the main class that the java launcher was
 * started with, and is empty if there is no version.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public class AppVersionTest {

    @Test
    public void fromTheJarsManifest(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("my app.jar");
        writeJar(jar, "1.2.0");
        assertEquals("1.2.0", MobilePlatform.readManifestVersion(jar + " --verbose"), "a path with a space, with arguments");
        assertEquals("1.2.0", MobilePlatform.readManifestVersion(jar.toString()));

        Path plain = dir.resolve("plain.jar");
        writeJar(plain, null);
        assertEquals("", MobilePlatform.readManifestVersion(plain.toString()), "no Implementation-Version");
        assertEquals("", MobilePlatform.readManifestVersion(dir.resolve("missing.jar").toString()));
    }

    @Test
    public void emptyWithoutOne() {
        assertEquals("", MobilePlatform.readManifestVersion(AppVersionTest.class.getName() + " arg"), "a class on the class path");
        assertEquals("", MobilePlatform.readManifestVersion("some.module/no.such.Main"));
        assertEquals("", MobilePlatform.readManifestVersion(""));
        assertEquals("", MobilePlatform.readManifestVersion("org.codehaus.plexus.classworlds.launcher.Launcher -q exec:java"),
                "Maven's launcher under exec:java");
    }

    private static void writeJar(Path jar, String version) throws Exception {
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        if (version != null) {
            manifest.getMainAttributes().put(Attributes.Name.IMPLEMENTATION_VERSION, version);
        }
        new JarOutputStream(Files.newOutputStream(jar), manifest).close();
    }

}
