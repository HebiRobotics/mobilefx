package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests the generated Android library module (manifest, build script, and keep rules), the files of the app
 * projects, and the Info.plist
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class MobilePackageFeatureTest {

    @Test
    public void sourceNamesOfMavenAndGradleModules() {
        Path module = Path.of("work", "app");
        assertEquals("app", MobilePackageFeature.getSourceName(module.resolve("target/classes")));
        assertEquals("app", MobilePackageFeature.getSourceName(module.resolve("build/classes/java/main")));
        assertEquals("app", MobilePackageFeature.getSourceName(module.resolve("build/resources/main")));
        assertEquals("mobilefx-controls-0.1.0", MobilePackageFeature.getSourceName(Path.of("lib", "mobilefx-controls-0.1.0.jar")));
    }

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
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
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
                """, MobilePackageFeature.createAndroidManifest("hello-fx", null,
                new TreeMap<>(Map.of("android.permission.INTERNET", "", "android.permission.CAMERA", "")), Map.of(),
                new TreeMap<>(Map.of("mobile-files", files, "mobile-ar", ar))));
    }

    @Test
    public void withoutModulesTheManifestIsAsBefore() {
        assertEquals("""
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application>
                        <meta-data android:name="us.hebi.mobile.library" android:value="hello" />
                        <activity android:name="us.hebi.mobile.platform.android.RequestActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:exported="false" />
                    </application>
                </manifest>
                """, MobilePackageFeature.createAndroidManifest("hello", null, Map.of(), Map.of(), Map.of()));
    }

    @Test
    public void queriesOfModulesGoIntoTheManifest() {
        String browser = MobilePackageFeature.extractManifestChildren("module!file", """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <queries>
                        <intent>
                            <action android:name="android.support.customtabs.action.CustomTabsService" />
                        </intent>
                    </queries>
                </manifest>
                """);
        assertEquals("", MobilePackageFeature.extractApplicationChildren("module!file", browser));
        assertEquals("""
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <queries>
                        <!-- mobile-browser -->
                        <intent>
                            <action android:name="android.support.customtabs.action.CustomTabsService" />
                        </intent>
                    </queries>
                    <application>
                        <meta-data android:name="us.hebi.mobile.library" android:value="hello" />
                        <activity android:name="us.hebi.mobile.platform.android.RequestActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:exported="false" />
                    </application>
                </manifest>
                """, MobilePackageFeature.createAndroidManifest("hello", null, Map.of(),
                Map.of("mobile-browser", MobilePackageFeature.extractQueries("module!file", browser)), Map.of()));
    }

    @Test
    public void queriesBlocksAroundTheApplicationAreJoined() {
        String module = MobilePackageFeature.extractManifestChildren("module!file", """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <queries>
                        <package android:name="com.android.chrome" />
                    </queries>
                    <application>
                        <meta-data android:name="us.hebi.test" android:value="one" />
                    </application>
                    <queries>
                        <package android:name="org.mozilla.firefox" />
                    </queries>
                </manifest>
                """);
        assertEquals("""
                <package android:name="com.android.chrome" />
                <package android:name="org.mozilla.firefox" />""", MobilePackageFeature.extractQueries("module!file", module));
        assertEquals("<meta-data android:name=\"us.hebi.test\" android:value=\"one\" />",
                MobilePackageFeature.extractApplicationChildren("module!file", module));
    }

    @Test
    public void callbackSchemeFillsTheIntentFilter() {
        String browser = MobilePackageFeature.fillProperties("module!file", MobilePackageFeature.extractManifestChildren("module!file", REDIRECT),
                Map.of("mobile.browser.callbackScheme", "com.example.app")::get);
        assertEquals("""
                <activity android:name="us.hebi.mobile.browser.android.RedirectActivity"
                          android:exported="true"
                          android:launchMode="singleTask">
                    <intent-filter>
                        <action android:name="android.intent.action.VIEW" />
                        <category android:name="android.intent.category.DEFAULT" />
                        <category android:name="android.intent.category.BROWSABLE" />
                        <data android:scheme="com.example.app" />
                    </intent-filter>
                </activity>""", MobilePackageFeature.extractApplicationChildren("module!file", browser));
    }

    @Test
    public void intentFilterOfAnUnsetPropertyIsLeftOut() {
        String browser = MobilePackageFeature.fillProperties("module!file", MobilePackageFeature.extractManifestChildren("module!file", REDIRECT),
                Map.of("mobile.browser.callbackScheme", "")::get);
        assertEquals("""
                <activity android:name="us.hebi.mobile.browser.android.RedirectActivity"
                          android:exported="true"
                          android:launchMode="singleTask">
                </activity>""", MobilePackageFeature.extractApplicationChildren("module!file", browser));
        assertEquals(browser, MobilePackageFeature.fillProperties("module!file",
                MobilePackageFeature.extractManifestChildren("module!file", REDIRECT), name -> null));
    }

    @Test
    public void unsetPropertyOutsideAnIntentFilterFails() {
        String module = MobilePackageFeature.extractManifestChildren("module!file", """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application>
                        <meta-data android:name="us.hebi.test" android:value="${mobile.test.value}" />
                        <provider android:authorities="${applicationId}.files" />
                    </application>
                </manifest>
                """);
        IllegalStateException unset = assertThrows(IllegalStateException.class,
                () -> MobilePackageFeature.fillProperties("module!file", module, name -> null));
        assertTrue(unset.getMessage().contains("module!file"), unset.getMessage());
        assertTrue(unset.getMessage().contains("-Dmobile.test.value"), unset.getMessage());
        assertEquals("""
                <meta-data android:name="us.hebi.test" android:value="one" />
                <provider android:authorities="${applicationId}.files" />""", MobilePackageFeature.extractApplicationChildren("module!file",
                MobilePackageFeature.fillProperties("module!file", module, Map.of("mobile.test.value", "one")::get)));
    }

    @Test
    public void callbackSchemeIsABareSchemeOtherThanHttp() {
        String browser = MobilePackageFeature.extractManifestChildren("module!file", REDIRECT);
        for (String scheme : List.of("com.example.app://callback", "1app", "my_app", "https", "HTTP", "com.Example.app")) {
            assertThrows(IllegalStateException.class, () -> MobilePackageFeature.fillProperties("module!file", browser,
                    Map.of("mobile.browser.callbackScheme", scheme)::get), scheme);
        }
        assertTrue(MobilePackageFeature.fillProperties("module!file", browser,
                Map.of("mobile.browser.callbackScheme", "app+test.v-2")::get).contains("android:scheme=\"app+test.v-2\""));
    }

    private static final String REDIRECT = """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <!-- Has the ${mobile.browser.callbackScheme} filter -->
                <application>
                    <activity android:name="us.hebi.mobile.browser.android.RedirectActivity"
                              android:exported="true"
                              android:launchMode="singleTask">
                        <intent-filter>
                            <action android:name="android.intent.action.VIEW" />
                            <category android:name="android.intent.category.DEFAULT" />
                            <category android:name="android.intent.category.BROWSABLE" />
                            <data android:scheme="${mobile.browser.callbackScheme}" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """;

    @Test
    public void permissionsOfModulesGoIntoTheManifest() {
        String camera = MobilePackageFeature.extractManifestChildren("module!file", """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.CAMERA" />
                    <!-- <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" /> -->
                    <uses-permission android:name="android.permission.RECORD_AUDIO" />
                </manifest>
                """);
        assertEquals(Map.of("android.permission.CAMERA", "", "android.permission.RECORD_AUDIO", ""), MobilePackageFeature.parsePermissions(camera));
        assertEquals("", MobilePackageFeature.extractApplicationChildren("module!file", camera));
    }

    @Test
    public void oneModuleBringsPermissionsAndComponents() {
        String files = MobilePackageFeature.extractManifestChildren("module!file", """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.INTERNET" />
                    <application>
                        <provider android:name="us.hebi.mobile.files.android.FilesProvider" android:exported="false" />
                    </application>
                </manifest>
                """);
        assertEquals(Map.of("android.permission.INTERNET", ""), MobilePackageFeature.parsePermissions(files));
        assertEquals("<provider android:name=\"us.hebi.mobile.files.android.FilesProvider\" android:exported=\"false\" />",
                MobilePackageFeature.extractApplicationChildren("module!file", files));
    }

    @Test
    public void permissionsKeepTheirAndroidAttributesUnlessModulesDiffer() {
        String bluetooth = MobilePackageFeature.extractManifestChildren("module!file", """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.BLUETOOTH_SCAN"
                                     android:usesPermissionFlags="neverForLocation" />
                    <uses-permission android:maxSdkVersion="30" android:name="android.permission.ACCESS_FINE_LOCATION" />
                    <uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30"></uses-permission>
                    <uses-permission android:name="android.permission.CAMERA" tools:node="remove" />
                </manifest>
                """);
        assertEquals(" android:maxSdkVersion=\"30\" android:usesPermissionFlags=\"neverForLocation\"", MobilePackageFeature.parsePermissions(
                "<uses-permission android:usesPermissionFlags=\"neverForLocation\" android:name=\"X\" android:maxSdkVersion=\"30\" />").get("X"));
        Map<String, String> permissions = new TreeMap<>();
        MobilePackageFeature.parsePermissions(bluetooth).forEach((name, attributes) -> MobilePackageFeature.addPermission(permissions, name, attributes));
        MobilePackageFeature.addPermission(permissions, "android.permission.ACCESS_FINE_LOCATION", "");
        MobilePackageFeature.addPermission(permissions, "android.permission.BLUETOOTH", " android:maxSdkVersion=\"30\"");
        assertEquals("""
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
                    <uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
                    <uses-permission android:name="android.permission.BLUETOOTH_SCAN" android:usesPermissionFlags="neverForLocation" />
                    <uses-permission android:name="android.permission.CAMERA" />
                    <application>
                        <meta-data android:name="us.hebi.mobile.library" android:value="hello" />
                        <activity android:name="us.hebi.mobile.platform.android.RequestActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:exported="false" />
                    </application>
                </manifest>
                """, MobilePackageFeature.createAndroidManifest("hello", null, permissions, Map.of(), Map.of()));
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
    public void otherManifestChildrenAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> applicationChildren("""
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.CAMERA" />
                    <uses-feature android:name="android.hardware.camera" android:required="false" />
                    <application>
                    </application>
                </manifest>
                """));
        assertTrue(refused.getMessage().startsWith("module!file has more than uses-permission, queries and application"), refused.getMessage());
        assertTrue(refused.getMessage().endsWith("<uses-feature android:name=\"android.hardware.camera\" android:required=\"false\" />"),
                refused.getMessage());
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
        return MobilePackageFeature.extractApplicationChildren("module!file", MobilePackageFeature.extractManifestChildren("module!file", fragment));
    }

    @Test
    public void androidNamesAreSnakeCase() {
        assertEquals("hello_fx", MobilePackageFeature.toSnakeCase("HelloFx"));
        assertEquals("sampler", MobilePackageFeature.toSnakeCase("Sampler"));
        assertEquals("http_server", MobilePackageFeature.toSnakeCase("HTTPServer"));
        assertEquals("my_ios_app", MobilePackageFeature.toSnakeCase("MyIOSApp"));
        assertEquals("ios", MobilePackageFeature.toSnakeCase("IOS"));
        assertEquals("mp3_player", MobilePackageFeature.toSnakeCase("Mp3Player"));
        assertEquals("hello2", MobilePackageFeature.toSnakeCase("Hello2"));
        assertEquals("hello", MobilePackageFeature.toSnakeCase("hello"));
        assertEquals("hello_world", MobilePackageFeature.toSnakeCase("hello_world"));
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
                <!-- A sample for the app that hosts libhello.dylib. Copy it into the Xcode project once as the
                     Info.plist of the target (INFOPLIST_FILE). From then on you edit the copy, including the wording of
                     the usage descriptions. Xcode merges it with the keys that the build settings generate. -->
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
                """, MobilePackageFeature.createInfoPlist("libhello.dylib", "", fragments));
    }

    @Test
    public void declaredLanguagesAreTheLocalizations() {
        assertEquals("""
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <!-- A sample for the app that hosts libhello.dylib. Copy it into the Xcode project once as the
                     Info.plist of the target (INFOPLIST_FILE). From then on you edit the copy, including the wording of
                     the usage descriptions. Xcode merges it with the keys that the build settings generate. -->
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
                """, MobilePackageFeature.createInfoPlist("libhello.dylib", "en,de,pt-PT,zh-Hant", Map.of("mobile-pictures", plist("""
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                """))));
    }

    @Test
    public void usageDescriptionsOfTheMetadataGoIntoTheInfoPlistAfterTheFragments() {
        Map<String, byte[]> plists = new LinkedHashMap<>();
        plists.put("mobile-pictures", plist("""
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                """));
        plists.put(MobileMetadata.FILE, MobilePackageFeature.createUsagePlist(Map.of("NSCameraUsageDescription", "Shows the camera & records.")));
        String sample = MobilePackageFeature.createInfoPlist("libhello.dylib", "", plists);
        assertTrue(sample.contains("""
                    <key>NSCameraUsageDescription</key>
                    <string>Shows the camera &amp; records.</string>
                """), sample);
        assertFalse(sample.contains("Takes pictures."));
    }

    @Test
    public void plistKeysAreTheTopLevelKeys() {
        assertEquals(Set.of("NSCameraUsageDescription", "UIBackgroundModes"), MobilePackageFeature.readPlistKeys("Info.plist", plist("""
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                    <key>UIBackgroundModes</key>
                    <dict>
                        <key>nested</key>
                        <string>audio</string>
                    </dict>
                """)));
    }

    @Test
    public void fragmentsWithoutDictAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.createInfoPlist("libhello.dylib", "",
                Map.of("module", "<plist version=\"1.0\"><array/></plist>".getBytes(StandardCharsets.UTF_8))));
        assertEquals("module!META-INF/mobile/ios/Partial-Info.plist has no <dict> of keys for the app's Info.plist", refused.getMessage());
    }

    @Test
    public void theManifestNamesTheMainClass() {
        assertEquals("""
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application>
                        <meta-data android:name="us.hebi.mobile.library" android:value="hello_fx" />
                        <meta-data android:name="us.hebi.mobile.main" android:value="us.hebi.mobilefx.example.hello.HelloFx" />
                        <activity android:name="us.hebi.mobile.platform.android.RequestActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:exported="false" />
                    </application>
                </manifest>
                """, MobilePackageFeature.createAndroidManifest("hello_fx", "us.hebi.mobilefx.example.hello.HelloFx", Map.of(), Map.of(), Map.of()));
    }

    @Test
    public void theManifestLeavesTheNamespaceToTheBuildScript() {
        String manifest = MobilePackageFeature.createAndroidManifest("hello", null, Map.of("android.permission.CAMERA", ""), Map.of(), Map.of());
        assertFalse(manifest.contains("package="), manifest);
        assertFalse(manifest.contains("<uses-sdk"), manifest);
        String script = MobilePackageFeature.createBuildScript("hello-fx", 36, "29", Map.of());
        assertTrue(script.contains("namespace = \"us.hebi.mobile.image.hello_fx\""), script);
        assertTrue(script.contains("compileSdk = providers.gradleProperty(\"compileSdk\").map(String::toInt).getOrElse(36)"), script);
        assertTrue(script.contains("minSdk = 29"), script);
        assertTrue(script.contains("options.compilerArgs.add(\"-Xlint:-options\")"), script);
        assertFalse(script.contains("dependencies {"), script);
    }

    @Test
    public void dependenciesAreOneCoordinatePerLine() {
        assertEquals(List.of("com.google.android.gms:play-services-maps:20.1.0", "androidx.core:core:1.13.1"),
                MobilePackageFeature.parseDependencies("module!file", """
                        # the map of the Maps app

                        com.google.android.gms:play-services-maps:20.1.0
                          androidx.core:core:1.13.1\r
                        """));
        assertEquals(List.of(), MobilePackageFeature.parseDependencies("module!file", "# none\n\n"));
    }

    @Test
    public void otherDependencyLinesAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.parseDependencies("module!file", """
                androidx.core:core:1.13.1
                androidx.core:core
                """));
        assertEquals("module!file:2 is no group:artifact:version but androidx.core:core", refused.getMessage());
        assertThrows(IllegalStateException.class, () -> MobilePackageFeature.parseDependencies("module!file", "androidx.core:core:1.13.1 # trailing"));
    }

    @Test
    public void eachCoordinateIsWrittenOnceUnderItsFirstJar() {
        Map<String, List<String>> dependencies = new LinkedHashMap<>();
        dependencies.put("mobile-maps", List.of("com.google.android.gms:play-services-maps:20.1.0", "androidx.core:core:1.13.1"));
        dependencies.put("mobile-camera", List.of("androidx.core:core:1.13.1"));
        dependencies.put("example-sampler", List.of("androidx.core:core:1.12.0"));
        String script = MobilePackageFeature.createBuildScript("sampler", 36, "29", dependencies);
        assertTrue(script.endsWith("""
                dependencies {
                    // mobile-maps
                    implementation("com.google.android.gms:play-services-maps:20.1.0")
                    implementation("androidx.core:core:1.13.1")

                    // example-sampler
                    implementation("androidx.core:core:1.12.0")
                }
                """), script);
    }

    private static final String ENTRIES = """
            {
              "mobile": [
                {
                  "name": "camera",
                  "condition": { "typeReached": "us.hebi.mobile.camera.MobileCamera" },
                  "android": { "manifest": "android/camera.xml", "dependencies": [ "androidx.camera:camera-core:1.4.0" ] }
                },
                { "name": "scanner", "android": { "manifest": "android/scanner.xml" } },
                {
                  "name": "maps",
                  "condition": { "typeReached": "us.hebi.mobile.maps.MobileMaps" },
                  "android": { "manifest": "android/maps.xml", "dependencies": [ "com.google.android.gms:play-services-maps:20.1.0" ] }
                }
              ]
            }
            """;

    private static MobileMetadataSelection selectCamera(Map<String, Map<String, byte[]>> sources) {
        SequencedMap<String, MobileMetadataSelection.ClassPathEntry> classPath = new LinkedHashMap<>();
        sources.forEach((source, files) -> classPath.put(source, new MobileMetadataSelection.ClassPathEntry(source.equals("mobile.jar")
                ? MobileMetadata.parse("mobile.jar!META-INF/mobile/mobile-metadata.json", ENTRIES.getBytes(StandardCharsets.UTF_8)) : null, files.keySet())));
        return new MobileMetadataSelection(classPath, name -> true, method -> true, "us.hebi.mobile.camera.MobileCamera"::equals, method -> true);
    }

    private static byte[] manifestPart(String permission, String component) {
        return ("""
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="%s" />
                    <application>
                        %s
                    </application>
                </manifest>
                """.formatted(permission, component)).getBytes(StandardCharsets.UTF_8);
    }

    @Test
    public void includedEntriesAddTheirManifestParts() {
        Map<String, Map<String, byte[]>> sources = new LinkedHashMap<>();
        sources.put("mobile.jar", Map.of(
                "android/camera.xml", manifestPart("android.permission.CAMERA", "<service android:name=\"Camera\" />"),
                "android/scanner.xml", manifestPart("android.permission.VIBRATE", "<service android:name=\"Scanner\" />"),
                "android/maps.xml", manifestPart("android.permission.ACCESS_FINE_LOCATION", "<service android:name=\"Maps\" />")));
        sources.put("plain.jar", Map.of("android/manifest.xml", manifestPart("android.permission.INTERNET", "<service android:name=\"Plain\" />")));
        Map<String, String> permissions = new TreeMap<>();
        Map<String, String> queries = new TreeMap<>();
        Map<String, String> components = new TreeMap<>();
        MobilePackageFeature.collectManifestParts(sources, selectCamera(sources), permissions, queries, components);
        assertEquals(Set.of("android.permission.CAMERA", "android.permission.VIBRATE", "android.permission.INTERNET"), permissions.keySet());
        assertEquals(Map.of(), queries);
        assertEquals(Map.of(
                "mobile.jar/camera", "<service android:name=\"Camera\" />",
                "mobile.jar/scanner", "<service android:name=\"Scanner\" />",
                "plain.jar", "<service android:name=\"Plain\" />"), components);
    }

    @Test
    public void includedEntriesAddTheirAndroidLibraries() {
        Map<String, Map<String, byte[]>> sources = new LinkedHashMap<>();
        sources.put("mobile.jar", Map.of("android/camera.xml", new byte[0], "android/scanner.xml", new byte[0], "android/maps.xml", new byte[0]));
        sources.put("plain.jar", Map.of("android/dependencies.txt", new byte[0]));
        Map<String, List<String>> dependencies = Map.of("mobile.jar", List.of("androidx.core:core:1.13.1"), "plain.jar", List.of("androidx.core:core:1.12.0"));
        Map<String, List<String>> libraries = MobilePackageFeature.collectAndroidLibraries(sources.keySet(), dependencies, selectCamera(sources));
        assertEquals(List.of("mobile.jar", "plain.jar"), List.copyOf(libraries.keySet()));
        assertEquals(List.of("androidx.core:core:1.13.1", "androidx.camera:camera-core:1.4.0"), libraries.get("mobile.jar"));
        assertEquals(List.of("androidx.core:core:1.12.0"), libraries.get("plain.jar"));
    }

    @Test
    public void dalvikClassesAndTheirNestedClassesAreKept() {
        assertEquals("""
                -keep class Top { *; }
                -keep class Top$* { *; }
                -keep class us.hebi.mobile.camera.android.DalvikCamera { *; }
                -keep class us.hebi.mobile.camera.android.DalvikCamera$* { *; }
                """, MobilePackageFeature.createKeepRules(new TreeSet<>(Set.of("us/hebi/mobile/camera/android/DalvikCamera.java", "Top.java"))));
    }

    @Test
    public void sourcePathsThatAreNoClassNameAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> MobilePackageFeature.createKeepRules(Set.of("us/hebi/mobile-camera/DalvikCamera.java")));
        assertEquals("The path of the Dalvik source META-INF/mobile/android/java/us/hebi/mobile-camera/DalvikCamera.java is no class name",
                refused.getMessage());
        assertThrows(IllegalStateException.class, () -> MobilePackageFeature.createKeepRules(Set.of("us/hebi/.java")));
    }

    @Test
    public void theAppsProjectGetsOnlyTheFilesItHasNot(@TempDir Path project) throws IOException {
        Files.writeString(project.resolve("gradle.properties"), "label=Mine\n");
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("gradle.properties", "label=Default\n".getBytes(StandardCharsets.UTF_8));
        files.put("app/build.gradle.kts", "plugins {}\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(List.of("app/build.gradle.kts"), MobilePackageFeature.writeProject(project, files));
        assertEquals("label=Mine\n", Files.readString(project.resolve("gradle.properties")));
        Files.writeString(project.resolve("app/build.gradle.kts"), "plugins { mine }\n");
        assertEquals(List.of(), MobilePackageFeature.writeProject(project, files));
        assertEquals("plugins { mine }\n", Files.readString(project.resolve("app/build.gradle.kts")));
    }

    @Test
    public void gradlewIsExecutable(@TempDir Path project) throws IOException {
        assumeTrue(Files.getFileStore(project).supportsFileAttributeView(PosixFileAttributeView.class), "no POSIX permissions");
        MobilePackageFeature.writeProject(project, Map.of("gradlew", "#!/bin/sh\n".getBytes(StandardCharsets.UTF_8)));
        assertTrue(Files.getPosixFilePermissions(project.resolve("gradlew")).containsAll(Set.of(PosixFilePermission.OWNER_EXECUTE,
                PosixFilePermission.GROUP_EXECUTE, PosixFilePermission.OTHERS_EXECUTE)));
    }

    @Test
    public void olderGradleAndPluginVersionsAreNoticed(@TempDir Path project) throws IOException {
        Map<String, byte[]> files = Map.of(
                "gradle/wrapper/gradle-wrapper.properties", "distributionUrl=https\\://services.gradle.org/distributions/gradle-9.8.1-bin.zip\n".getBytes(StandardCharsets.UTF_8),
                "build.gradle.kts", "plugins {\n    id(\"com.android.application\") version \"9.4.1\" apply false\n}\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(List.of(), MobilePackageFeature.findOlderVersions(project, files));

        Files.createDirectories(project.resolve("gradle/wrapper"));
        Files.writeString(project.resolve("gradle/wrapper/gradle-wrapper.properties"), "distributionUrl=https\\://services.gradle.org/distributions/gradle-9.10-all.zip\n");
        Files.writeString(project.resolve("build.gradle.kts"), "plugins {\n    id(\"com.android.application\") version \"9.4\" apply false\n}\n");
        String name = project.getFileName().toString();
        assertEquals(List.of(name + "/build.gradle.kts uses AGP 9.4, the generator writes 9.4.1; delete the file to get the current default"),
                MobilePackageFeature.findOlderVersions(project, files));

        Files.writeString(project.resolve("gradle/wrapper/gradle-wrapper.properties"), "distributionUrl=https\\://services.gradle.org/distributions/gradle-8.14.3-bin.zip\n");
        Files.writeString(project.resolve("build.gradle.kts"), "plugins {\n    id(\"com.android.application\") version libs.versions.agp apply false\n}\n");
        assertEquals(List.of(name + "/gradle/wrapper/gradle-wrapper.properties uses Gradle 8.14.3, the generator writes 9.8.1; delete the"
                + " file to get the current default"), MobilePackageFeature.findOlderVersions(project, files));
    }

    @Test
    public void theProjectIncludesTheModuleByARelativePath(@TempDir Path app) {
        Path module = app.resolve("target").resolve("android");
        assertEquals("../target/android", MobilePackageFeature.computeRelativePath(app.resolve("android"), module));
        assertEquals("../../" + app.getFileName() + "/target/android",
                MobilePackageFeature.computeRelativePath(app.resolveSibling("elsewhere").resolve("android"), module));
        String settings = MobilePackageFeature.createSettingsScript("HelloFx", "../target/android");
        assertTrue(settings.contains("""
                rootProject.name = "HelloFx"
                """), settings);
        assertTrue(settings.contains("""
                project(":mobile").projectDir = file("../target/android")
                """), settings);
    }

    @Test
    public void theApplicationIdIsThePackageOfTheMainClass() {
        assertEquals("us.hebi.mobilefx.example.hello", MobilePackageFeature.getApplicationId(null, "us.hebi.mobilefx.example.hello.HelloFx"));
        assertEquals("com.example.app", MobilePackageFeature.getApplicationId("com.example.app", "us.hebi.mobilefx.example.hello.HelloFx"));
        assertEquals("com.example.app", MobilePackageFeature.getApplicationId("com.example.app", null));
        assertThrows(IllegalStateException.class, () -> MobilePackageFeature.getApplicationId(null, ""));
        assertThrows(IllegalStateException.class, () -> MobilePackageFeature.getApplicationId("", "Main"));
    }

    @Test
    public void gradlePropertiesHaveTheIdentityAndTheSdkLevels() {
        assertEquals("""
                # The application id, which is also the namespace of the app project
                applicationId=us.hebi.mobilefx.example.hello
                # The name under the launcher icon
                label=Caf\\u00e9 \\\\ Bar
                # The lowest Android API level, at least the one the image is built for (android.api)
                minSdk=28
                # The Android API level that the app and the generated library module :mobile compile against
                compileSdk=36
                # The API level the app targets, which Google Play raises every year
                targetSdk=36
                # The app and :mobile compile at Java 8, because Gradle on GraalVM can't build the JDK image for a higher level
                android.javaCompile.suppressSourceTargetDeprecationWarning=true
                """, MobilePackageFeature.createGradleProperties("us.hebi.mobilefx.example.hello", "Café \\ Bar", "28", 36));
    }

    @Test
    public void packagesOfModulesAreCollectedByPackageDirectory() {
        Map<String, Map<String, byte[]>> sources = new LinkedHashMap<>();
        sources.put("mobilefx-host", Map.of("ios/packages/MobileFxHost/Package.swift", bytes("// swift-tools-version:5.9\n"),
                "ios/packages/MobileFxHost/Sources/MobileFxHost/Host.swift", bytes("import UIKit\n"),
                "ios/Partial-Info.plist", bytes("<plist/>")));
        sources.put("mobile-maps", Map.of("ios/packages/MobileMaps/Package.swift", bytes("// maps\n")));
        assertEquals(List.of("MobileFxHost/Package.swift", "MobileFxHost/Sources/MobileFxHost/Host.swift", "MobileMaps/Package.swift"),
                List.copyOf(MobilePackageFeature.collectIosPackages(sources).keySet()));

        sources.put("mobile-other", Map.of("ios/packages/MobileMaps/Package.swift", bytes("// other\n")));
        IllegalStateException twice = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.collectIosPackages(sources));
        assertEquals("Two class path entries contain the Swift package file ios/packages/MobileMaps/Package.swift", twice.getMessage());
    }

    @Test
    public void packageFileOutsideAPackageDirectoryIsRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.collectIosPackages(
                Map.of("module", Map.of("ios/packages/Package.swift", bytes("// swift-tools-version:5.9\n")))));
        assertEquals("module!META-INF/mobile/ios/packages/Package.swift is in no package directory of META-INF/mobile/ios/packages/",
                refused.getMessage());
    }

    @Test
    public void projectFilesGetThePropertiesFilledAndGitignoreBecomesDotGitignore() {
        Map<String, byte[]> project = MobilePackageFeature.collectIosProject(Map.of("mobilefx-host", Map.of(
                "ios/project/gitignore", bytes("xcuserdata/\n"),
                "ios/project/HelloFx.xcodeproj/project.pbxproj", bytes("PRODUCT_BUNDLE_IDENTIFIER = ${mobile.app.id};\n"
                        + "IPHONEOS_DEPLOYMENT_TARGET = ${mobile.ios.min};\nFRAMEWORK_SEARCH_PATHS = ${mobile.target}/iphoneos;\n"),
                "ios/Partial-Info.plist", bytes("<plist/>"))),
                Map.of("mobile.app.id", "com.example.hello", "mobile.ios.min", "15.0", "mobile.target", "../target")::get);
        assertEquals(List.of(".gitignore", "HelloFx.xcodeproj/project.pbxproj"), List.copyOf(project.keySet()));
        assertEquals("xcuserdata/\n", new String(project.get(".gitignore"), StandardCharsets.UTF_8));
        assertEquals("PRODUCT_BUNDLE_IDENTIFIER = com.example.hello;\nIPHONEOS_DEPLOYMENT_TARGET = 15.0;\n"
                + "FRAMEWORK_SEARCH_PATHS = ../target/iphoneos;\n", new String(project.get("HelloFx.xcodeproj/project.pbxproj"), StandardCharsets.UTF_8));
    }

    @Test
    public void unknownPropertyIsRefusedWithTheFilesName() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> MobilePackageFeature.collectIosProject(
                Map.of("module", Map.of("ios/project/App/App.swift", bytes("let name = \"${mobile.app.nmae}\"\n"))), name -> null));
        assertEquals("module!META-INF/mobile/ios/project/App/App.swift asks for ${mobile.app.nmae}, which the image build has no value for",
                refused.getMessage());
        assertThrows(IllegalStateException.class, () -> MobilePackageFeature.fillProjectProperties("module!file",
                "${mobile.app.main}", Map.of("mobile.app.main", "")::get));
    }

    @Test
    public void quotesAndBackslashesAreRefused() {
        assertThrows(IllegalStateException.class, () -> MobilePackageFeature.fillProjectProperties("module!file",
                "\"${mobile.app.label}\"", Map.of("mobile.app.label", "Joe's \"App\"")::get));
        assertThrows(IllegalStateException.class, () -> MobilePackageFeature.fillProjectProperties("module!file",
                "\"${mobile.app.label}\"", Map.of("mobile.app.label", "A\\B")::get));
        assertEquals("\"Joe's App\"", MobilePackageFeature.fillProjectProperties("module!file",
                "\"${mobile.app.label}\"", Map.of("mobile.app.label", "Joe's App")::get));
    }

    @Test
    public void bytesThatAreNoUtf8AreCopiedAsTheyAre() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', '$', '{', 'm', '}', (byte) 0xff};
        Map<String, byte[]> project = MobilePackageFeature.collectIosProject(Map.of("module", Map.of("ios/project/App/Assets/icon.png", png)),
                name -> {
                    throw new AssertionError(name);
                });
        assertArrayEquals(png, project.get("App/Assets/icon.png"));
    }

    @Test
    public void theAppsInfoPlistHasTheSamplesKeysWithoutTheCopyComment() {
        String app = MobilePackageFeature.createAppInfoPlist(MobilePackageFeature.createInfoPlist("libhello.dylib", "", Map.of("mobile-pictures", plist("""
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                """))));
        assertEquals("""
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <!-- The image build wrote this file once with the keys that the modules ask for. Now it belongs to the app, including
                     the wording of the usage descriptions. target/mobile/ios/Info.plist.sample shows what a later build asks for. -->
                <plist version="1.0">
                <dict>
                    <key>NSCameraUsageDescription</key>
                    <string>Takes pictures.</string>
                </dict>
                </plist>
                """, app);
    }

    @Test
    public void anotherXcodeProjectKeepsTheBuildsProjectOut(@TempDir Path app) throws IOException {
        Path project = app.resolve("ios");
        Map<String, byte[]> files = Map.of("App.xcodeproj/project.pbxproj", bytes("// !$*UTF8*$!\n"), "App/main.swift", bytes("// app\n"));
        assertFalse(MobilePackageFeature.hasOtherProject(project, files));
        Files.createDirectories(project);
        assertFalse(MobilePackageFeature.hasOtherProject(project, files));

        MobilePackageFeature.writeProject(project, files);
        Files.delete(project.resolve("App.xcodeproj/project.pbxproj"));
        assertFalse(MobilePackageFeature.hasOtherProject(project, files));

        Files.createDirectories(project.resolve("Sampler.xcodeproj"));
        assertTrue(MobilePackageFeature.hasOtherProject(project, files));
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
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
