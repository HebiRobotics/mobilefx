package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The manifest of the generated Android library with what modules add to the application
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class MobilePackageFeatureTest {

    @Test
    public void componentsOfModulesGoIntoTheApplication() {
        String files = MobilePackageFeature.applicationChildren("module!file", """
                <?xml version="1.0" encoding="utf-8"?>
                <!-- Children of <application> that share files of the app with other apps -->
                <application xmlns:android="http://schemas.android.com/apk/res/android">

                    <!-- The authority is the app's -->
                    <provider
                        android:name="us.hebi.mobile.files.android.FilesProvider"
                        android:authorities="${applicationId}.files"
                        android:exported="false" />

                </application>
                """);
        // A jar that was built on Windows
        String ar = MobilePackageFeature.applicationChildren("module!file", """
                <application xmlns:android="http://schemas.android.com/apk/res/android">
                    <meta-data android:name="com.google.ar.core" android:value="optional" />
                </application>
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
    public void attributesOfTheApplicationAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.applicationChildren("module!file", """
                <application xmlns:android="http://schemas.android.com/apk/res/android" android:largeHeap="true">
                </application>
                """));
        assertTrue(refused.getMessage().startsWith("module!file has more than xmlns:android on <application>"), refused.getMessage());
        assertTrue(refused.getMessage().endsWith("android:largeHeap=\"true\""), refused.getMessage());
    }

    @Test
    public void otherNamespacesAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.applicationChildren("module!file", """
                <application xmlns:android="http://schemas.android.com/apk/res/android"
                             xmlns:tools="http://schemas.android.com/tools">
                    <meta-data android:name="com.google.ar.core" android:value="optional" tools:replace="android:value" />
                </application>
                """));
        assertTrue(refused.getMessage().endsWith("xmlns:tools=\"http://schemas.android.com/tools\""), refused.getMessage());
    }

    @Test
    public void bareComponentsAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.applicationChildren("module!file",
                "<meta-data android:name=\"com.google.ar.core\" android:value=\"optional\" />"));
        assertTrue(refused.getMessage().startsWith("module!file has no <application> ... </application>"), refused.getMessage());
    }

    @Test
    public void androidNamesAreSnakeCase() {
        assertEquals("device_check", MobilePackageFeature.snakeCase("DeviceCheck"));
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
                """, MobilePackageFeature.infoPlist("libhello.dylib", fragments));
    }

    @Test
    public void fragmentsWithoutDictAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.infoPlist("libhello.dylib",
                Map.of("module", "<plist version=\"1.0\"><array/></plist>".getBytes(StandardCharsets.UTF_8))));
        assertEquals("module!META-INF/mobile/ios/Partial-Info.plist has no <dict> of keys for the app's Info.plist", refused.getMessage());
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
