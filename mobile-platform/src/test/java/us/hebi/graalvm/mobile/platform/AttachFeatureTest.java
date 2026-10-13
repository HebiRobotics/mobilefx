package us.hebi.graalvm.mobile.platform;

import org.junit.jupiter.api.Test;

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
public class AttachFeatureTest {

    @Test
    public void componentsOfModulesGoIntoTheApplication() {
        String files = AttachFeature.applicationChildren("module!file", """
                <?xml version="1.0" encoding="utf-8"?>
                <!-- Children of <application> that share files of the app with other apps -->
                <application xmlns:android="http://schemas.android.com/apk/res/android">

                    <!-- The authority is the app's -->
                    <provider
                        android:name="us.hebi.graalvm.mobile.files.android.FilesProvider"
                        android:authorities="${applicationId}.files"
                        android:exported="false" />

                </application>
                """);
        // A jar that was built on Windows
        String ar = AttachFeature.applicationChildren("module!file", """
                <application xmlns:android="http://schemas.android.com/apk/res/android">
                    <meta-data android:name="com.google.ar.core" android:value="optional" />
                </application>
                """.replace("\n", "\r\n"));
        assertEquals("""
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="us.hebi.graalvm.mobile.image.hello_fx">
                    <uses-sdk android:minSdkVersion="26" />
                    <uses-permission android:name="android.permission.CAMERA" />
                    <uses-permission android:name="android.permission.INTERNET" />
                    <application>
                        <meta-data android:name="us.hebi.graalvm.mobile.library" android:value="hello-fx" />
                        <activity android:name="us.hebi.graalvm.mobile.platform.android.RequestActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:exported="false" />
                        <!-- mobile-ar -->
                        <meta-data android:name="com.google.ar.core" android:value="optional" />
                        <!-- mobile-files -->
                        <provider
                            android:name="us.hebi.graalvm.mobile.files.android.FilesProvider"
                            android:authorities="${applicationId}.files"
                            android:exported="false" />
                    </application>
                </manifest>
                """, AttachFeature.androidManifest("hello-fx", "26",
                new TreeSet<>(Set.of("android.permission.INTERNET", "android.permission.CAMERA")),
                new TreeMap<>(Map.of("mobile-files", files, "mobile-ar", ar))));
    }

    @Test
    public void withoutModulesTheManifestIsAsBefore() {
        assertEquals("""
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="us.hebi.graalvm.mobile.image.hello">
                    <uses-sdk android:minSdkVersion="21" />
                    <application>
                        <meta-data android:name="us.hebi.graalvm.mobile.library" android:value="hello" />
                        <activity android:name="us.hebi.graalvm.mobile.platform.android.RequestActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar" android:exported="false" />
                    </application>
                </manifest>
                """, AttachFeature.androidManifest("hello", "21", Set.of(), Map.of()));
    }

    @Test
    public void attributesOfTheApplicationAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> AttachFeature.applicationChildren("module!file", """
                <application xmlns:android="http://schemas.android.com/apk/res/android" android:largeHeap="true">
                </application>
                """));
        assertTrue(refused.getMessage().startsWith("module!file has more than xmlns:android on <application>"), refused.getMessage());
        assertTrue(refused.getMessage().endsWith("android:largeHeap=\"true\""), refused.getMessage());
    }

    @Test
    public void otherNamespacesAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> AttachFeature.applicationChildren("module!file", """
                <application xmlns:android="http://schemas.android.com/apk/res/android"
                             xmlns:tools="http://schemas.android.com/tools">
                    <meta-data android:name="com.google.ar.core" android:value="optional" tools:replace="android:value" />
                </application>
                """));
        assertTrue(refused.getMessage().endsWith("xmlns:tools=\"http://schemas.android.com/tools\""), refused.getMessage());
    }

    @Test
    public void bareComponentsAreRefused() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> AttachFeature.applicationChildren("module!file",
                "<meta-data android:name=\"com.google.ar.core\" android:value=\"optional\" />"));
        assertTrue(refused.getMessage().startsWith("module!file has no <application> ... </application>"), refused.getMessage());
    }

}
