package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reading mobile-metadata.json into its holders
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
public class MobileMetadataTest {

    static final String CAMERA = """
            {
              "mobile": [
                {
                  "name": "camera",
                  "condition": { "typeReached": "us.hebi.mobile.camera.MobileCamera" },
                  "android": {
                    "permissions": [
                      "android.permission.CAMERA",
                      "android.permission.RECORD_AUDIO"
                    ],
                    "sources": [ "android/java/us/hebi/mobile/camera/android/DalvikCamera.java" ],
                    "natives": [ "native/android/mobile_camera.c" ]
                  },
                  "ios": {
                    "usageDescriptions": {
                      "NSCameraUsageDescription": "Shows the camera and records videos with it.",
                      "NSMicrophoneUsageDescription": "Records the sound of a video."
                    },
                    "natives": [ "native/ios/mobile_camera.m" ]
                  }
                }
              ]
            }
            """;

    static MobileMetadata parse(String json) {
        return MobileMetadata.parse("camera.jar", json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void readsTheCameraExample() {
        MobileMetadata metadata = parse(CAMERA);
        assertEquals(1, metadata.entries.size());
        MobileMetadata.Entry camera = metadata.entries.getFirst();
        assertEquals("camera", camera.name);
        assertEquals("us.hebi.mobile.camera.MobileCamera", camera.typeReached);
        assertEquals(List.of("android.permission.CAMERA", "android.permission.RECORD_AUDIO"), camera.android.permissions);
        assertEquals(List.of("android/java/us/hebi/mobile/camera/android/DalvikCamera.java"), camera.android.sources);
        assertEquals(List.of("native/android/mobile_camera.c"), camera.android.natives);
        assertEquals(List.of(), camera.android.dependencies);
        assertNull(camera.android.manifest);
        assertEquals(List.of("NSCameraUsageDescription", "NSMicrophoneUsageDescription"), List.copyOf(camera.ios.usageDescriptions.keySet()));
        assertEquals("Records the sound of a video.", camera.ios.usageDescriptions.get("NSMicrophoneUsageDescription"));
        assertEquals(List.of("native/ios/mobile_camera.m"), camera.ios.natives);
        assertNull(camera.ios.plist);
    }

    @Test
    public void anEntryWithoutConditionIsUnconditional() {
        MobileMetadata.Entry browser = parse("""
                { "mobile": [ { "name": "browser", "android": { "dependencies": [ "androidx.webkit:webkit:1.18.0" ], "manifest": "android/browser.xml" } } ] }
                """).entries.getFirst();
        assertNull(browser.typeReached);
        assertEquals(List.of("androidx.webkit:webkit:1.18.0"), browser.android.dependencies);
        assertEquals("android/browser.xml", browser.android.manifest);
        assertEquals(Map.of(), browser.ios.usageDescriptions);
    }

    @Test
    public void readsExports() {
        MobileMetadata.Entry camera = parse(CAMERA.replace("\"natives\"", "\"exports\": [ \"mobile_camera_start\" ], \"natives\"")).entries.getFirst();
        assertEquals(List.of("mobile_camera_start"), camera.android.exports);
        assertEquals(List.of("mobile_camera_start"), camera.ios.exports);
        assertEquals(List.of(), parse(CAMERA).entries.getFirst().android.exports);
        assertEquals(List.of(), parse(CAMERA).entries.getFirst().ios.exports);
    }

    @Test
    public void readsMethodReached() {
        MobileMetadata.Entry camera = parse(CAMERA.replace("\"typeReached\": \"us.hebi.mobile.camera.MobileCamera\"",
                "\"methodReached\": [ \"us.hebi.mobile.camera.MobileCamera#open\", \"us.hebi.mobile.camera.MobileCamera#record\" ]")).entries.getFirst();
        assertNull(camera.typeReached);
        assertEquals(List.of("us.hebi.mobile.camera.MobileCamera#open", "us.hebi.mobile.camera.MobileCamera#record"), camera.methodReached);
        assertEquals(List.of(), parse(CAMERA).entries.getFirst().methodReached);
    }

    @Test
    public void aConditionNeedsExactlyOneNonEmptyKey() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> parse(CAMERA.replace("\"typeReached\": \"us.hebi.mobile.camera.MobileCamera\"",
                "\"typeReached\": \"us.hebi.mobile.camera.MobileCamera\", \"methodReached\": [ \"us.hebi.mobile.camera.MobileCamera#open\" ]")));
        assertEquals("camera.jar: mobile[0].condition has not exactly one of typeReached and methodReached", error.getMessage());
        error = assertThrows(IllegalStateException.class, () -> parse(CAMERA.replace("\"typeReached\": \"us.hebi.mobile.camera.MobileCamera\"", "\"methodReached\": []")));
        assertEquals("camera.jar: mobile[0].condition.methodReached is empty", error.getMessage());
    }

    @Test
    public void anUnknownKeyIsAnError() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> parse(CAMERA.replace("\"natives\": [ \"native/ios", "\"frameworks\": [ \"native/ios")));
        assertEquals("camera.jar: unknown key mobile[0].ios.frameworks", error.getMessage());
        error = assertThrows(IllegalStateException.class, () -> parse(CAMERA.replace("typeReached", "fieldReached")));
        assertEquals("camera.jar: unknown key mobile[0].condition.fieldReached", error.getMessage());
        error = assertThrows(IllegalStateException.class, () -> parse("{ \"mobile\": [], \"version\": 1 }"));
        assertEquals("camera.jar: unknown key version", error.getMessage());
    }

    @Test
    public void anEntryCannotNameTheFixedParts() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> parse(CAMERA.replace("\"natives\": [ \"native/ios", "\"plist\": \"ios/Partial-Info.plist\", \"natives\": [ \"native/ios")));
        assertEquals("camera.jar: mobile[0].ios.plist is ios/Partial-Info.plist, which is read for every jar already", error.getMessage());
    }

    @Test
    public void aWrongTypeIsAnError() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> parse(CAMERA.replace("\"sources\": [ \"android/java/us/hebi/mobile/camera/android/DalvikCamera.java\" ]", "\"sources\": \"x\"")));
        assertEquals("camera.jar: mobile[0].android.sources is no list", error.getMessage());
        error = assertThrows(IllegalStateException.class, () -> parse("{ \"mobile\": [ { \"condition\": {} } ] }"));
        assertEquals("camera.jar: mobile[0] has no name", error.getMessage());
    }

}
