package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The manifest of the generated Android library with what modules add to the application, and the class path
 * of the Dalvik sources
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class MobilePackageFeatureTest {

    @Test
    public void componentsOfModulesGoIntoTheApplication() {
        String files = applicationChildren("""
                <?xml version="1.0" encoding="utf-8"?>
                <!-- An <application> that shares files of the app with other apps -->
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application>

                        <!-- The authority is the app's -->
                        <provider
                            android:name="us.hebi.mobile.files.android.FilesProvider"
                            android:authorities="${applicationId}.files"
                            android:exported="false" />

                    </application>
                </manifest>
                """);
        // A jar that was built on Windows
        String ar = applicationChildren("""
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application>
                        <meta-data android:name="com.google.ar.core" android:value="optional" />
                    </application>
                </manifest>
                """.replace("\n", "\r\n"));
        assertEquals("""
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="us.hebi.mobile.image.hello_fx">
                    <uses-sdk android:minSdkVersion="26" />
                    <uses-permission android:name="android.permission.CAMERA" />
                    <uses-permission android:name="android.permission.INTERNET" />
                    <application>
                        <meta-data android:name="us.hebi.mobile.library" android:value="hello-fx" />
                        <activity android:name="us.hebi.mobile.platform.android.RequestActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:exported="false" />
                        <!-- mobile-ar -->
                        <meta-data android:name="com.google.ar.core" android:value="optional" />
                        <!-- mobile-files -->
                        <provider
                            android:name="us.hebi.mobile.files.android.FilesProvider"
                            android:authorities="${applicationId}.files"
                            android:exported="false" />
                    </application>
                </manifest>
                """, MobilePackageFeature.androidManifest("hello-fx", "26",
                new TreeSet<>(Set.of("android.permission.INTERNET", "android.permission.CAMERA")),
                new TreeMap<>(Map.of("mobile-files", files, "mobile-ar", ar))));
    }

    @Test
    public void withoutModulesTheManifestIsAsBefore() {
        assertEquals("""
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="us.hebi.mobile.image.hello">
                    <uses-sdk android:minSdkVersion="21" />
                    <application>
                        <meta-data android:name="us.hebi.mobile.library" android:value="hello" />
                        <activity android:name="us.hebi.mobile.platform.android.RequestActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:exported="false" />
                    </application>
                </manifest>
                """, MobilePackageFeature.androidManifest("hello", "21", Set.of(), Map.of()));
    }

    @Test
    public void permissionsOfModulesGoIntoTheManifest() {
        String camera = MobilePackageFeature.manifestChildren("module!file", """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.CAMERA" />
                    <!-- <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" /> -->
                    <uses-permission android:name="android.permission.RECORD_AUDIO" />
                </manifest>
                """);
        assertEquals(Set.of("android.permission.CAMERA", "android.permission.RECORD_AUDIO"), MobilePackageFeature.permissions(camera));
        assertEquals("", MobilePackageFeature.applicationChildren("module!file", camera));
    }

    @Test
    public void oneModuleBringsPermissionsAndComponents() {
        String files = MobilePackageFeature.manifestChildren("module!file", """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.INTERNET" />
                    <application>
                        <provider android:name="us.hebi.mobile.files.android.FilesProvider" android:exported="false" />
                    </application>
                </manifest>
                """);
        assertEquals(Set.of("android.permission.INTERNET"), MobilePackageFeature.permissions(files));
        assertEquals("<provider android:name=\"us.hebi.mobile.files.android.FilesProvider\" android:exported=\"false\" />",
                MobilePackageFeature.applicationChildren("module!file", files));
    }

    @Test
    public void attributesOfTheApplicationAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> applicationChildren("""
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application android:largeHeap="true">
                    </application>
                </manifest>
                """));
        assertTrue(refused.getMessage().startsWith("module!file has more than xmlns:android on <application>"), refused.getMessage());
        assertTrue(refused.getMessage().endsWith("android:largeHeap=\"true\""), refused.getMessage());
    }

    @Test
    public void otherNamespacesAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> applicationChildren("""
                <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                          xmlns:tools="http://schemas.android.com/tools">
                    <application>
                        <meta-data android:name="com.google.ar.core" android:value="optional" tools:replace="android:value" />
                    </application>
                </manifest>
                """));
        assertTrue(refused.getMessage().startsWith("module!file has more than xmlns:android on <manifest>"), refused.getMessage());
        assertTrue(refused.getMessage().endsWith("xmlns:tools=\"http://schemas.android.com/tools\""), refused.getMessage());
    }

    @Test
    public void applicationWithoutManifestIsRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> applicationChildren("""
                <application xmlns:android="http://schemas.android.com/apk/res/android">
                    <meta-data android:name="com.google.ar.core" android:value="optional" />
                </application>
                """));
        assertTrue(refused.getMessage().startsWith("module!file has no <manifest> ... </manifest>"), refused.getMessage());
    }

    @Test
    public void bareComponentsAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> applicationChildren(
                "<meta-data android:name=\"com.google.ar.core\" android:value=\"optional\" />"));
        assertTrue(refused.getMessage().startsWith("module!file has no <manifest> ... </manifest>"), refused.getMessage());
    }

    private static String applicationChildren(String fragment) {
        return MobilePackageFeature.applicationChildren("module!file", MobilePackageFeature.manifestChildren("module!file", fragment));
    }

    @Test
    public void androidNamesAreSnakeCase() {
        assertEquals("hello_fx", MobilePackageFeature.snakeCase("HelloFx"));
        assertEquals("sampler", MobilePackageFeature.snakeCase("Sampler"));
        assertEquals("http_server", MobilePackageFeature.snakeCase("HTTPServer"));
        assertEquals("my_ios_app", MobilePackageFeature.snakeCase("MyIOSApp"));
        assertEquals("ios", MobilePackageFeature.snakeCase("IOS"));
        assertEquals("mp3_player", MobilePackageFeature.snakeCase("Mp3Player"));
        assertEquals("hello2", MobilePackageFeature.snakeCase("Hello2"));
        assertEquals("hello", MobilePackageFeature.snakeCase("hello"));
        assertEquals("hello_world", MobilePackageFeature.snakeCase("hello_world"));
    }

    @Test
    public void keysOfModulesGoIntoTheInfoPlist() {
        Map<String, byte[]> fragments = new TreeMap<>();
        fragments.put("mobile-camera", plist("""
                    <key>NSCameraUsageDescription</key>
                    <string>Shows the camera &amp; records videos.</string>
                    <key>UIApplicationSceneManifest</key>
                    <dict>
                        <key>UIApplicationSupportsMultipleScenes</key>
                        <false/>
                        <key>UISceneConfigurations</key>
                        <dict/>
                    </dict>
                """));
        fragments.put("mobile-pictures", plist("""
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                    <key>CFBundleURLTypes</key>
                    <array>
                        <dict>
                            <key>CFBundleURLSchemes</key>
                            <array>
                                <string>hebi</string>
                            </array>
                        </dict>
                    </array>
                """));
        assertEquals("""
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <!-- A sample for the app that hosts libhello.dylib: copy it into the Xcode project once as the target's Info.plist
                     (INFOPLIST_FILE), from then on it is yours, the wording of the usage descriptions too. Xcode merges it
                     with the keys the build settings generate. -->
                <plist version="1.0">
                <dict>
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                    <key>UIApplicationSceneManifest</key>
                    <dict>
                        <key>UIApplicationSupportsMultipleScenes</key>
                        <false/>
                        <key>UISceneConfigurations</key>
                        <dict/>
                    </dict>
                    <key>CFBundleURLTypes</key>
                    <array>
                        <dict>
                            <key>CFBundleURLSchemes</key>
                            <array>
                                <string>hebi</string>
                            </array>
                        </dict>
                    </array>
                </dict>
                </plist>
                """, MobilePackageFeature.infoPlist("libhello.dylib", "", fragments));
    }

    @Test
    public void declaredLanguagesAreTheLocalizations() {
        assertEquals("""
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <!-- A sample for the app that hosts libhello.dylib: copy it into the Xcode project once as the target's Info.plist
                     (INFOPLIST_FILE), from then on it is yours, the wording of the usage descriptions too. Xcode merges it
                     with the keys the build settings generate. -->
                <plist version="1.0">
                <dict>
                    <key>CFBundleLocalizations</key>
                    <array>
                        <string>en</string>
                        <string>de</string>
                        <string>pt-PT</string>
                        <string>zh-Hant</string>
                    </array>
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                </dict>
                </plist>
                """, MobilePackageFeature.infoPlist("libhello.dylib", "en,de,pt-PT,zh-Hant", Map.of("mobile-pictures", plist("""
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                """))));
    }

    @Test
    public void fragmentsWithoutDictAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.infoPlist("libhello.dylib", "",
                Map.of("module", "<plist version=\"1.0\"><array/></plist>".getBytes(StandardCharsets.UTF_8))));
        assertEquals("module!META-INF/mobile/ios/Partial-Info.plist has no <dict> of keys for the app's Info.plist", refused.getMessage());
    }

    @Test
    public void sampleManifestNamesTheImagesMainClass() {
        String manifest = MobilePackageFeature.sampleManifest("libhello_fx.so", true, "us.hebi.mobilefx.example.hello.HelloFx");
        assertTrue(manifest.contains("<meta-data android:name=\"us.hebi.mobilefx.application\" android:value=\"us.hebi.mobilefx.example.hello.HelloFx\" />"),
                manifest);
    }

    // the host's libraries after android.jar, an aar as its classes.jar and without one as nothing
    @Test
    public void androidLibrariesJoinTheDalvikClassPath(@TempDir Path directory) throws IOException {
        Path androidJar = Files.write(directory.resolve("android.jar"), new byte[0]);
        Path jar = Files.write(directory.resolve("plain.jar"), new byte[0]);
        Path aar = Files.write(directory.resolve("core-1.56.0.aar"), zip("classes.jar", "the classes"));
        Path resources = Files.write(directory.resolve("resources.aar"), zip("res/values/values.xml", "<resources/>"));
        Path extracted = directory.resolve("libraries");
        String classPath = MobilePackageFeature.javacClassPath(androidJar,
                String.join(File.pathSeparator, jar.toString(), "", aar.toString(), resources.toString()), extracted);
        Path classes = extracted.resolve("2-core-1.56.0.aar.jar");
        assertEquals(String.join(File.pathSeparator, androidJar.toString(), jar.toString(), classes.toString()), classPath);
        assertEquals("the classes", Files.readString(classes));
        assertEquals(androidJar.toString(), MobilePackageFeature.javacClassPath(androidJar, null, extracted));
    }

    @Test
    public void missingAndroidLibrariesAreRefused(@TempDir Path directory) {
        Path missing = directory.resolve("missing.aar");
        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> MobilePackageFeature.javacClassPath(directory.resolve("android.jar"), missing.toString(), directory));
        assertEquals("-Dmobile.android.classpath names " + missing + ", which is no file", refused.getMessage());
    }

    private static byte[] zip(String name, String content) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    private static byte[] plist(String keys) {
        return ("""
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <plist version="1.0">
                <dict>
                """ + keys + """
                </dict>
                </plist>
                """).getBytes(StandardCharsets.UTF_8);
    }

}
