package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.io.IOException;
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
 * Checks which metadata entries of the incubator an image includes for the types and methods that are reached
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class IncubatorMetadataSelectionTest {

    @Test
    public void onlyTheReviewPromptBringsPlaysLibrary() throws IOException {
        String store = "us.hebi.mobile.incubator.store.MobileStore";
        String review = "android/java/us/hebi/mobile/store/android/DalvikStoreReview.java";
        MobileMetadataSelection listing = selectIncubator(store, store + "#openStoreListing");
        assertTrue(listing.getExcludedFiles("incubator.jar").contains(review));
        assertFalse(listing.getExcludedFiles("incubator.jar").contains("android/java/us/hebi/mobile/store/android/DalvikStore.java"));
        assertEquals(Map.of(), MobilePackageFeature.collectAndroidLibraries(List.of("incubator.jar"), Map.of(), listing));

        MobileMetadataSelection prompt = selectIncubator(store, store + "#requestReview");
        assertFalse(prompt.getExcludedFiles("incubator.jar").contains(review));
        assertEquals(Map.of("incubator.jar", List.of("com.google.android.play:review:2.0.2")),
                MobilePackageFeature.collectAndroidLibraries(List.of("incubator.jar"), Map.of(), prompt));
    }

    @Test
    public void onlyExactNotificationsDeclareExactAlarms() throws IOException {
        String notifications = "us.hebi.mobile.incubator.notifications.MobileNotifications";
        String exactAlarm = "android.permission.SCHEDULE_EXACT_ALARM";
        MobileMetadataSelection inexact = selectIncubator(notifications,
                Set.of(notifications + "#schedule", notifications + "#getPending")::contains);
        assertTrue(inexact.getAndroidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(inexact.getAndroidPermissions().contains(exactAlarm));
        assertTrue(inexact.describeExcludedEntries().stream().anyMatch(entry -> entry.contains("notifications-exact") && entry.contains("not reached")));

        MobileMetadataSelection exact = selectIncubator(notifications, "us.hebi.mobile.incubator.notifications.LocalNotification$Builder#setExact");
        assertTrue(exact.getAndroidPermissions().contains(exactAlarm));
    }

    @Test
    public void onlyRegisteringForPushBringsFirebase() throws IOException {
        String push = "us.hebi.mobile.incubator.notifications.MobilePush";
        String dalvikPush = "android/java/us/hebi/mobile/notifications/android/DalvikPush.java";
        String service = "android/java/us/hebi/mobile/notifications/android/DalvikPushService.java";
        MobileMetadataSelection listening = selectIncubator(push, push + "#addMessageListener");
        assertTrue(listening.getExcludedFiles("incubator.jar").containsAll(List.of(dalvikPush, service, "android/push.xml")));
        assertFalse(listening.getExcludedFiles("incubator.jar").contains("native/android/mobile_push.c"));
        assertFalse(listening.getExcludedFiles("incubator.jar").contains("native/ios/mobile_notification_center.m"));
        assertEquals(Map.of(), MobilePackageFeature.collectAndroidLibraries(List.of("incubator.jar"), Map.of(), listening));

        MobileMetadataSelection registering = selectIncubator(push, push + "#register");
        assertFalse(registering.getExcludedFiles("incubator.jar").contains(dalvikPush));
        assertFalse(registering.getExcludedFiles("incubator.jar").contains(service));
        assertFalse(registering.getExcludedFiles("incubator.jar").contains("android/push.xml"));
        assertEquals(Map.of("incubator.jar", List.of("com.google.firebase:firebase-messaging:26.0.2")),
                MobilePackageFeature.collectAndroidLibraries(List.of("incubator.jar"), Map.of(), registering));
        assertFalse(registering.getAndroidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(registering.getAndroidPermissions().contains("android.permission.RECEIVE_BOOT_COMPLETED"));
    }

    @Test
    public void onlySchedulingDeclaresTheBootReceiver() throws IOException {
        String notifications = "us.hebi.mobile.incubator.notifications.MobileNotifications";
        String boot = "android.permission.RECEIVE_BOOT_COMPLETED";
        MobileMetadataSelection asking = selectIncubator(notifications, notifications + "#requestPermission");
        assertTrue(asking.getAndroidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(asking.getAndroidPermissions().contains(boot));
        assertTrue(asking.getExcludedFiles("incubator.jar").contains("android/notifications.xml"));

        MobileMetadataSelection scheduling = selectIncubator(notifications, notifications + "#schedule");
        assertTrue(scheduling.getAndroidPermissions().contains(boot));
        assertFalse(scheduling.getExcludedFiles("incubator.jar").contains("android/notifications.xml"));
    }

    @Test
    public void everyConditionNamesAnExistingTypeOrMethod() throws IOException {
        assertDoesNotThrow(() -> selectIncubator("none", name -> false));
    }

    @Test
    public void nothingReachedIncludesNothing() throws IOException {
        MobileMetadataSelection none = selectIncubator("none", name -> false);
        assertEquals(List.of(), none.describeIncludedEntries());
        assertEquals(Set.of(), none.getAndroidPermissions());
        assertEquals(Map.of(), none.getIosUsageDescriptions());
        assertTrue(none.getExcludedFiles("incubator.jar").containsAll(List.of("android/bluetooth.xml", "native/ios/mobile_bluetooth.m",
                "native/ios/mobile_audio.m", "native/ios/mobile_notification_center.m")));
    }

    @Test
    public void bluetoothAndAudioComeWithTheirTypes() throws IOException {
        MobileMetadataSelection bluetooth = selectIncubator("us.hebi.mobile.incubator.bluetooth.MobileBluetooth", name -> false);
        assertEquals(Set.of("NSBluetoothAlwaysUsageDescription"), bluetooth.getIosUsageDescriptions().keySet());
        assertEquals(Set.of(), bluetooth.getAndroidPermissions());
        assertFalse(bluetooth.getExcludedFiles("incubator.jar").contains("android/bluetooth.xml"));
        assertTrue(bluetooth.getExcludedFiles("incubator.jar").contains("native/ios/mobile_audio.m"));

        MobileMetadataSelection audio = selectIncubator("us.hebi.mobile.incubator.audio.MobileAudio", name -> false);
        assertEquals(Set.of("NSMicrophoneUsageDescription"), audio.getIosUsageDescriptions().keySet());
        assertEquals(Set.of("android.permission.RECORD_AUDIO"), audio.getAndroidPermissions());
        assertFalse(audio.getExcludedFiles("incubator.jar").contains("native/android/mobile_audio_record.c"));
        assertTrue(audio.getExcludedFiles("incubator.jar").contains("native/ios/mobile_bluetooth.m"));
    }

    @Test
    public void soundClipsAskForNothing() throws IOException {
        List<String> files = List.of("android/java/us/hebi/mobile/audio/android/DalvikSoundPool.java", "native/android/mobile_sound_clip.c",
                "native/ios/mobile_sound_clip.m");
        assertTrue(selectIncubator("none", name -> false).getExcludedFiles("incubator.jar").containsAll(files));

        MobileMetadataSelection clip = selectIncubator("us.hebi.mobile.incubator.audio.SoundClip", name -> false);
        assertEquals(Set.of(), clip.getAndroidPermissions());
        assertEquals(Map.of(), clip.getIosUsageDescriptions());
        assertTrue(files.stream().noneMatch(clip.getExcludedFiles("incubator.jar")::contains));
        assertTrue(clip.getExcludedFiles("incubator.jar").contains("native/android/mobile_audio.c"));
        assertTrue(clip.getExcludedFiles("incubator.jar").contains("native/ios/mobile_audio.m"));
    }

    @Test
    public void recordingAndAudioAskForTheMicrophoneAlike() throws IOException {
        SequencedMap<String, MobileMetadataSelection.ClassPathEntry> classPath = new LinkedHashMap<>();
        classPath.put("platform.jar", classPathEntry("platform.jar", Path.of("..", "mobilefx-platform", "src", "main", "resources", "META-INF", "mobile")));
        classPath.put("incubator.jar", classPathEntry("incubator.jar", Path.of("src", "main", "resources", "META-INF", "mobile")));
        MobileMetadataSelection both = new MobileMetadataSelection(classPath, name -> load(name) != null, IncubatorMetadataSelectionTest::methodExists,
                "us.hebi.mobile.incubator.audio.MobileAudio"::equals, "us.hebi.mobile.camera.MobileCamera#startRecording"::equals);
        assertTrue(both.describeIncludedEntries().stream().anyMatch(entry -> entry.startsWith("platform.jar's microphone ")));
        assertTrue(both.describeIncludedEntries().stream().anyMatch(entry -> entry.startsWith("incubator.jar's audio ")));
        assertTrue(both.getIosUsageDescriptions().containsKey("NSMicrophoneUsageDescription"));
    }

    // The metadata of this module, with one type and one method reached
    private static MobileMetadataSelection selectIncubator(String type, String method) throws IOException {
        return selectIncubator(type, method::equals);
    }

    private static MobileMetadataSelection selectIncubator(String type, Predicate<String> methods) throws IOException {
        SequencedMap<String, MobileMetadataSelection.ClassPathEntry> classPath = new LinkedHashMap<>();
        classPath.put("incubator.jar", classPathEntry("incubator.jar", Path.of("src", "main", "resources", "META-INF", "mobile")));
        return new MobileMetadataSelection(classPath, name -> load(name) != null, IncubatorMetadataSelectionTest::methodExists, type::equals, methods);
    }

    // The META-INF/mobile folder of a module, as it would be in the jar with that name
    private static MobileMetadataSelection.ClassPathEntry classPathEntry(String source, Path mobile) throws IOException {
        Set<String> files;
        try (Stream<Path> walk = Files.walk(mobile)) {
            files = walk.filter(Files::isRegularFile).map(file -> mobile.relativize(file).toString().replace('\\', '/')).collect(Collectors.toSet());
        }
        return new MobileMetadataSelection.ClassPathEntry(MobileMetadata.parse(source + "!META-INF/mobile/mobile-metadata.json",
                Files.readAllBytes(mobile.resolve("mobile-metadata.json"))), files);
    }

    // As the image build checks it: a method of that name declared by the class itself
    private static boolean methodExists(String name) {
        int hash = name.indexOf('#');
        Class<?> type = hash < 0 ? null : load(name.substring(0, hash));
        return type != null && Stream.of(type.getDeclaredMethods()).anyMatch(method -> method.getName().equals(name.substring(hash + 1)));
    }

    private static Class<?> load(String name) {
        try {
            return Class.forName(name, false, IncubatorMetadataSelectionTest.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

}
