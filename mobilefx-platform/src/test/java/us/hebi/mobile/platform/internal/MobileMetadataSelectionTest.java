package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Which metadata entries an image includes, from reached types and methods
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
public class MobileMetadataSelectionTest {

    private static final String CAMERA = "us.hebi.mobile.camera.MobileCamera";
    private static final String DALVIK_CAMERA = "android/java/us/hebi/mobile/camera/android/DalvikCamera.java";
    private static final String SHARED = "native/android/mobile_camera.c";
    private static final String OPEN = CAMERA + "#open";

    private static final String METADATA = """
            {
              "mobile": [
                {
                  "name": "camera",
                  "condition": { "typeReached": "us.hebi.mobile.camera.MobileCamera" },
                  "android": {
                    "permissions": [ "android.permission.CAMERA" ],
                    "sources": [ "android/java/us/hebi/mobile/camera/android/DalvikCamera.java" ],
                    "natives": [ "native/android/mobile_camera.c" ]
                  },
                  "ios": { "usageDescriptions": { "NSCameraUsageDescription": "Shows the camera." } }
                },
                {
                  "name": "shared",
                  "android": { "natives": [ "native/android/mobile_camera.c" ] }
                }
              ]
            }
            """;

    private static SequencedMap<String, MobileMetadataSelection.ClassPathEntry> classPath(String json, Set<String> files) {
        SequencedMap<String, MobileMetadataSelection.ClassPathEntry> classPath = new LinkedHashMap<>();
        classPath.put("plain.jar", new MobileMetadataSelection.ClassPathEntry(null, Set.of("native/android/plain.c")));
        classPath.put("camera.jar", new MobileMetadataSelection.ClassPathEntry(MobileMetadata.parse("camera.jar!META-INF/mobile/mobile-metadata.json",
                json.getBytes(StandardCharsets.UTF_8)), files));
        return classPath;
    }

    private static MobileMetadataSelection select(boolean reached) {
        return new MobileMetadataSelection(classPath(METADATA, Set.of(DALVIK_CAMERA, SHARED, "native/ios/other.m")), CAMERA::equals,
                method -> true, name -> reached, method -> true);
    }

    private static MobileMetadataSelection selectByMethod(Predicate<String> methodExists, boolean reached) {
        String json = METADATA.replace("{ \"typeReached\": \"us.hebi.mobile.camera.MobileCamera\" }", "{ \"methodReached\": [ \"" + OPEN + "\" ] }");
        return new MobileMetadataSelection(classPath(json, Set.of(DALVIK_CAMERA, SHARED)), CAMERA::equals, methodExists, name -> true,
                method -> reached && method.equals(OPEN));
    }

    @Test
    public void aReachedTypeIncludesItsEntry() {
        MobileMetadataSelection selection = select(true);
        assertEquals(Set.of(), selection.excludedFiles("camera.jar"));
        assertEquals(Set.of("android.permission.CAMERA"), selection.androidPermissions());
        assertEquals("Shows the camera.", selection.iosUsageDescriptions().get("NSCameraUsageDescription"));
        assertEquals("camera.jar's camera", selection.iosUsageEntries().get("NSCameraUsageDescription"));
        assertEquals(List.of("camera.jar's camera (" + CAMERA + " reached)", "camera.jar's shared (no condition)"), selection.includedEntries());
        assertEquals(List.of(), selection.excludedEntries());
    }

    @Test
    public void anUnreachedTypeLeavesOutWhatOnlyItsEntryNames() {
        MobileMetadataSelection selection = select(false);
        assertEquals(Set.of(DALVIK_CAMERA), selection.excludedFiles("camera.jar"));
        assertEquals(Set.of(), selection.excludedFiles("plain.jar"));
        assertEquals(Set.of(), selection.androidPermissions());
        assertTrue(selection.iosUsageDescriptions().isEmpty());
        assertEquals(List.of("camera.jar's camera (" + CAMERA + " not reached)"), selection.excludedEntries());
    }

    @Test
    public void aReachedMethodIncludesItsEntry() {
        MobileMetadataSelection selection = selectByMethod(OPEN::equals, true);
        assertEquals(Set.of(), selection.excludedFiles("camera.jar"));
        assertEquals(List.of("camera.jar's camera (" + OPEN + " reached)", "camera.jar's shared (no condition)"), selection.includedEntries());
        assertTrue(selection.report().contains("\"methodReached\""));
    }

    @Test
    public void anUnreachedMethodLeavesOutItsEntry() {
        MobileMetadataSelection selection = selectByMethod(OPEN::equals, false);
        assertEquals(Set.of(DALVIK_CAMERA), selection.excludedFiles("camera.jar"));
        assertEquals(List.of("camera.jar's camera (" + OPEN + " not reached)"), selection.excludedEntries());
    }

    @Test
    public void anUnknownMethodIsAnError() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> selectByMethod(method -> false, true));
        assertEquals("camera.jar!META-INF/mobile/mobile-metadata.json: entry camera has the unknown method " + OPEN + " in its condition", error.getMessage());
    }

    @Test
    public void aMissingPathIsAnError() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> new MobileMetadataSelection(classPath(METADATA, Set.of(SHARED)),
                CAMERA::equals, method -> true, name -> true, method -> true));
        assertEquals("camera.jar!META-INF/mobile/mobile-metadata.json: entry camera names " + DALVIK_CAMERA + ", which camera.jar does not contain", error.getMessage());
    }

    @Test
    public void anUnknownClassIsAnError() {
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> new MobileMetadataSelection(classPath(METADATA, Set.of(DALVIK_CAMERA, SHARED)),
                name -> false, method -> true, name -> true, method -> true));
        assertEquals("camera.jar!META-INF/mobile/mobile-metadata.json: entry camera has the unknown class " + CAMERA + " in its condition", error.getMessage());
    }

    @Test
    public void theReportIsDeterministic() {
        String report = select(false).report();
        assertEquals(report, select(false).report());
        List<String> order = List.of("\"source\": \"camera.jar\"", "\"name\": \"camera\"", "\"held\": false", "\"included\": false", "\"name\": \"shared\"", "\"held\": true");
        int last = -1;
        for (String part : order) {
            int index = report.indexOf(part, last + 1);
            assertTrue(index > last, () -> part + " is missing or out of order in\n" + report);
            last = index;
        }
        assertFalse(report.contains("plain.jar"));
    }

    @Test
    public void onlyTheReviewPromptBringsPlaysLibrary() throws IOException {
        String store = "us.hebi.mobile.store.MobileStore";
        String review = "android/java/us/hebi/mobile/store/android/DalvikStoreReview.java";
        MobileMetadataSelection listing = selectPlatform(store, store + "#openStoreListing");
        assertTrue(listing.excludedFiles("platform.jar").contains(review));
        assertFalse(listing.excludedFiles("platform.jar").contains("android/java/us/hebi/mobile/store/android/DalvikStore.java"));
        assertEquals(Map.of(), MobilePackageFeature.androidLibraries(List.of("platform.jar"), Map.of(), listing));

        MobileMetadataSelection prompt = selectPlatform(store, store + "#requestReview");
        assertFalse(prompt.excludedFiles("platform.jar").contains(review));
        assertEquals(Map.of("platform.jar", List.of("com.google.android.play:review:2.0.2")),
                MobilePackageFeature.androidLibraries(List.of("platform.jar"), Map.of(), prompt));
    }

    @Test
    public void onlyExactNotificationsDeclareExactAlarms() throws IOException {
        String notifications = "us.hebi.mobile.notifications.MobileNotifications";
        String exactAlarm = "android.permission.SCHEDULE_EXACT_ALARM";
        MobileMetadataSelection inexact = selectPlatform(notifications,
                Set.of(notifications + "#schedule", notifications + "#getPending")::contains);
        assertTrue(inexact.androidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(inexact.androidPermissions().contains(exactAlarm));
        assertTrue(inexact.excludedEntries().stream().anyMatch(entry -> entry.contains("notifications-exact") && entry.contains("not reached")));

        MobileMetadataSelection exact = selectPlatform(notifications, "us.hebi.mobile.notifications.Notification$Builder#exact");
        assertTrue(exact.androidPermissions().contains(exactAlarm));
    }

    @Test
    public void onlyRegisteringForPushBringsFirebase() throws IOException {
        String push = "us.hebi.mobile.notifications.MobilePush";
        String dalvikPush = "android/java/us/hebi/mobile/notifications/android/DalvikPush.java";
        String service = "android/java/us/hebi/mobile/notifications/android/DalvikPushService.java";
        MobileMetadataSelection listening = selectPlatform(push, push + "#addMessageListener");
        assertTrue(listening.excludedFiles("platform.jar").containsAll(List.of(dalvikPush, service, "android/push.xml")));
        assertFalse(listening.excludedFiles("platform.jar").contains("native/android/mobile_push.c"));
        assertFalse(listening.excludedFiles("platform.jar").contains("native/ios/mobile_notification_center.m"));
        assertEquals(Map.of(), MobilePackageFeature.androidLibraries(List.of("platform.jar"), Map.of(), listening));

        MobileMetadataSelection registering = selectPlatform(push, push + "#register");
        assertFalse(registering.excludedFiles("platform.jar").contains(dalvikPush));
        assertFalse(registering.excludedFiles("platform.jar").contains(service));
        assertFalse(registering.excludedFiles("platform.jar").contains("android/push.xml"));
        assertEquals(Map.of("platform.jar", List.of("com.google.firebase:firebase-messaging:26.0.2")),
                MobilePackageFeature.androidLibraries(List.of("platform.jar"), Map.of(), registering));
        assertFalse(registering.androidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(registering.androidPermissions().contains("android.permission.RECEIVE_BOOT_COMPLETED"));
    }

    @Test
    public void onlySchedulingDeclaresTheBootReceiver() throws IOException {
        String notifications = "us.hebi.mobile.notifications.MobileNotifications";
        String boot = "android.permission.RECEIVE_BOOT_COMPLETED";
        MobileMetadataSelection asking = selectPlatform(notifications, notifications + "#requestPermission");
        assertTrue(asking.androidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(asking.androidPermissions().contains(boot));
        assertTrue(asking.excludedFiles("platform.jar").contains("android/notifications.xml"));

        MobileMetadataSelection scheduling = selectPlatform(notifications, notifications + "#schedule");
        assertTrue(scheduling.androidPermissions().contains(boot));
        assertFalse(scheduling.excludedFiles("platform.jar").contains("android/notifications.xml"));
    }

    // This module's own metadata, with one type and one method reached
    private static MobileMetadataSelection selectPlatform(String type, String method) throws IOException {
        return selectPlatform(type, method::equals);
    }

    private static MobileMetadataSelection selectPlatform(String type, Predicate<String> methods) throws IOException {
        Path mobile = Path.of("src", "main", "resources", "META-INF", "mobile");
        Set<String> files;
        try (Stream<Path> walk = Files.walk(mobile)) {
            files = walk.filter(Files::isRegularFile).map(file -> mobile.relativize(file).toString().replace('\\', '/')).collect(Collectors.toSet());
        }
        SequencedMap<String, MobileMetadataSelection.ClassPathEntry> classPath = new LinkedHashMap<>();
        classPath.put("platform.jar", new MobileMetadataSelection.ClassPathEntry(MobileMetadata.parse("platform.jar!META-INF/mobile/mobile-metadata.json",
                Files.readAllBytes(mobile.resolve("mobile-metadata.json"))), files));
        return new MobileMetadataSelection(classPath, name -> true, name -> true, type::equals, methods);
    }

}
