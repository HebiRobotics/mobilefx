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
 * The desktop's app version from the manifest of the java launcher's -jar file or main class, empty without one
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public class AppVersionTest {

    @Test
    public void fromTheJarsManifest(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("my app.jar");
        writeJar(jar, "1.2.0");
        assertEquals("1.2.0", MobilePlatform.manifestVersion(jar + " --verbose"), "a path with a space, with arguments");
        assertEquals("1.2.0", MobilePlatform.manifestVersion(jar.toString()));

        Path plain = dir.resolve("plain.jar");
        writeJar(plain, null);
        assertEquals("", MobilePlatform.manifestVersion(plain.toString()), "no Implementation-Version");
        assertEquals("", MobilePlatform.manifestVersion(dir.resolve("missing.jar").toString()));
    }

    @Test
    public void emptyWithoutOne() {
        assertEquals("", MobilePlatform.manifestVersion(AppVersionTest.class.getName() + " arg"), "a class on the class path");
        assertEquals("", MobilePlatform.manifestVersion("some.module/no.such.Main"));
        assertEquals("", MobilePlatform.manifestVersion(""));
        assertEquals("", MobilePlatform.manifestVersion("org.codehaus.plexus.classworlds.launcher.Launcher -q exec:java"),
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
