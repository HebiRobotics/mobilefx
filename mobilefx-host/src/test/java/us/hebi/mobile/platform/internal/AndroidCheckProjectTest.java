package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Writes two Android projects, which CI compiles with Gradle against the newest platform in the Android SDK of the
 * runner. One has every entry of the mobile-metadata.json files on the class path, and the other one has none of the
 * conditional entries.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class AndroidCheckProjectTest {

    @Test
    public void writesTheProjectWithEveryEntry() throws IOException, URISyntaxException {
        Path main = writeProject("every", true).resolve("src").resolve("main");
        assertTrue(Files.isRegularFile(main.resolve("java/us/hebi/mobile/camera/android/DalvikCamera.java")));
        assertTrue(Files.isRegularFile(main.resolve("java/us/hebi/mobilefx/web/android/DalvikWebView.java")));
        assertTrue(Files.isRegularFile(main.resolve("java/us/hebi/mobile/bluetooth/android/DalvikBluetooth.java")));
    }

    @Test
    public void writesTheProjectWithNoConditionalEntry() throws IOException, URISyntaxException {
        Path main = writeProject("none", false).resolve("src").resolve("main");
        assertFalse(Files.exists(main.resolve("java/us/hebi/mobile/camera/android")));
        assertFalse(Files.exists(main.resolve("java/us/hebi/mobilefx/web/android")));
        assertFalse(Files.exists(main.resolve("java/us/hebi/mobile/bluetooth/android")));
    }

    // Writes the app project to target/android-check/<name>/android with an empty placeholder for the image, and
    // returns the library module in target/android-check/<name>/target/android
    private static Path writeProject(String name, boolean reached) throws IOException, URISyntaxException {
        Path check = Path.of("target", "android-check", name).toAbsolutePath();
        Path image = check.resolve("target").resolve("AndroidCheck.so");
        Path module = check.resolve("target").resolve("android");
        Path project = check.resolve("android");
        delete(check);
        Files.createDirectories(image.getParent());
        Files.createFile(image);

        Map<String, Map<String, byte[]>> sources = new LinkedHashMap<>();
        Map<String, MobileMetadata> metadata = new LinkedHashMap<>();
        Map<String, List<String>> dependencies = new LinkedHashMap<>();
        for (Path entry : classPathEntries()) {
            MobilePackageFeature.readEntry(entry, sources, metadata, dependencies);
        }
        MobileMetadataSelection selection = MobilePackageFeature.select(sources, metadata, type -> true, method -> true, type -> reached, method -> reached);
        assertEquals(reached, selection.describeExcludedEntries().isEmpty());

        MobilePackageFeature.writeAndroid(image, project, sources, dependencies, selection,
                "us.hebi.mobile.check.AndroidCheck", compileSdk(), minSdk());

        Path main = module.resolve("src").resolve("main");
        assertTrue(Files.isRegularFile(module.resolve("build.gradle.kts")));
        assertTrue(Files.isRegularFile(main.resolve("AndroidManifest.xml")));
        assertTrue(Files.isRegularFile(main.resolve("java/us/hebi/mobile/platform/android/RequestActivity.java")));
        assertTrue(Files.isRegularFile(main.resolve("java/us/hebi/mobilefx/host/android/FxActivity.java")));
        assertTrue(Files.isRegularFile(main.resolve("jniLibs/arm64-v8a/libandroid_check.so")));
        assertTrue(Files.isRegularFile(project.resolve("settings.gradle.kts")));
        assertTrue(Files.isRegularFile(project.resolve("gradlew")));
        return module;
    }

    // The class path entries with a META-INF/mobile/mobile-metadata.json, jars or target/classes directories
    private static Set<Path> classPathEntries() throws IOException, URISyntaxException {
        Set<Path> entries = new LinkedHashSet<>();
        String name = "META-INF/mobile/" + MobileMetadata.FILE;
        for (URL url : Collections.list(AndroidCheckProjectTest.class.getClassLoader().getResources(name))) {
            if (url.getProtocol().equals("jar")) {
                entries.add(Path.of(((JarURLConnection) url.openConnection()).getJarFileURL().toURI()));
            } else {
                entries.add(Path.of(url.toURI()).getParent().getParent().getParent());
            }
        }
        assertTrue(entries.size() >= 3, "mobilefx-platform, mobilefx-incubator and mobilefx-host, not " + entries);
        return entries;
    }

    // The newest platform in $ANDROID_HOME. Nothing gets compiled without an Android SDK, so the minSdk is enough there
    private static int compileSdk() throws IOException {
        String sdk = System.getenv("ANDROID_HOME");
        if (sdk != null && Files.isDirectory(Path.of(sdk, "platforms"))) {
            return MobilePackageFeature.findCompileSdk(sdk);
        }
        return Integer.parseInt(minSdk());
    }

    private static String minSdk() {
        return Objects.requireNonNull(System.getProperty("mobile.check.minSdk"), "surefire sets mobile.check.minSdk");
    }

    // Every run needs a new project, since MobilePackageFeature.writeProject keeps the existing files of an app project
    private static void delete(Path directory) throws IOException {
        if (Files.exists(directory)) {
            try (var paths = Files.walk(directory)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

}
