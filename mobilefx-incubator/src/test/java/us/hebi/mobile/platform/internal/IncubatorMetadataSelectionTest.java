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
 * Which of the incubator's metadata entries an image includes, from reached types and methods
 *
 * @author Florian Enner
 * @since 02 Dec 2026
 */
public class IncubatorMetadataSelectionTest {

    @Test
    public void onlyTheReviewPromptBringsPlaysLibrary() throws IOException {
        String store = "us.hebi.mobile.incubator.store.MobileStore";
        String review = "android/java/us/hebi/mobile/store/android/DalvikStoreReview.java";
        MobileMetadataSelection listing = selectIncubator(store, store + "#openStoreListing");
        assertTrue(listing.excludedFiles("incubator.jar").contains(review));
        assertFalse(listing.excludedFiles("incubator.jar").contains("android/java/us/hebi/mobile/store/android/DalvikStore.java"));
        assertEquals(Map.of(), MobilePackageFeature.androidLibraries(List.of("incubator.jar"), Map.of(), listing));

        MobileMetadataSelection prompt = selectIncubator(store, store + "#requestReview");
        assertFalse(prompt.excludedFiles("incubator.jar").contains(review));
        assertEquals(Map.of("incubator.jar", List.of("com.google.android.play:review:2.0.2")),
                MobilePackageFeature.androidLibraries(List.of("incubator.jar"), Map.of(), prompt));
    }

    @Test
    public void onlyExactNotificationsDeclareExactAlarms() throws IOException {
        String notifications = "us.hebi.mobile.incubator.notifications.MobileNotifications";
        String exactAlarm = "android.permission.SCHEDULE_EXACT_ALARM";
        MobileMetadataSelection inexact = selectIncubator(notifications,
                Set.of(notifications + "#schedule", notifications + "#getPending")::contains);
        assertTrue(inexact.androidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(inexact.androidPermissions().contains(exactAlarm));
        assertTrue(inexact.excludedEntries().stream().anyMatch(entry -> entry.contains("notifications-exact") && entry.contains("not reached")));

        MobileMetadataSelection exact = selectIncubator(notifications, "us.hebi.mobile.incubator.notifications.LocalNotification$Builder#exact");
        assertTrue(exact.androidPermissions().contains(exactAlarm));
    }

    @Test
    public void onlyRegisteringForPushBringsFirebase() throws IOException {
        String push = "us.hebi.mobile.incubator.notifications.MobilePush";
        String dalvikPush = "android/java/us/hebi/mobile/notifications/android/DalvikPush.java";
        String service = "android/java/us/hebi/mobile/notifications/android/DalvikPushService.java";
        MobileMetadataSelection listening = selectIncubator(push, push + "#addMessageListener");
        assertTrue(listening.excludedFiles("incubator.jar").containsAll(List.of(dalvikPush, service, "android/push.xml")));
        assertFalse(listening.excludedFiles("incubator.jar").contains("native/android/mobile_push.c"));
        assertFalse(listening.excludedFiles("incubator.jar").contains("native/ios/mobile_notification_center.m"));
        assertEquals(Map.of(), MobilePackageFeature.androidLibraries(List.of("incubator.jar"), Map.of(), listening));

        MobileMetadataSelection registering = selectIncubator(push, push + "#register");
        assertFalse(registering.excludedFiles("incubator.jar").contains(dalvikPush));
        assertFalse(registering.excludedFiles("incubator.jar").contains(service));
        assertFalse(registering.excludedFiles("incubator.jar").contains("android/push.xml"));
        assertEquals(Map.of("incubator.jar", List.of("com.google.firebase:firebase-messaging:26.0.2")),
                MobilePackageFeature.androidLibraries(List.of("incubator.jar"), Map.of(), registering));
        assertFalse(registering.androidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(registering.androidPermissions().contains("android.permission.RECEIVE_BOOT_COMPLETED"));
    }

    @Test
    public void onlySchedulingDeclaresTheBootReceiver() throws IOException {
        String notifications = "us.hebi.mobile.incubator.notifications.MobileNotifications";
        String boot = "android.permission.RECEIVE_BOOT_COMPLETED";
        MobileMetadataSelection asking = selectIncubator(notifications, notifications + "#requestPermission");
        assertTrue(asking.androidPermissions().contains("android.permission.POST_NOTIFICATIONS"));
        assertFalse(asking.androidPermissions().contains(boot));
        assertTrue(asking.excludedFiles("incubator.jar").contains("android/notifications.xml"));

        MobileMetadataSelection scheduling = selectIncubator(notifications, notifications + "#schedule");
        assertTrue(scheduling.androidPermissions().contains(boot));
        assertFalse(scheduling.excludedFiles("incubator.jar").contains("android/notifications.xml"));
    }

    @Test
    public void everyConditionNamesAnExistingTypeOrMethod() throws IOException {
        assertDoesNotThrow(() -> selectIncubator("none", name -> false));
    }

    // This module's own metadata, with one type and one method reached
    private static MobileMetadataSelection selectIncubator(String type, String method) throws IOException {
        return selectIncubator(type, method::equals);
    }

    private static MobileMetadataSelection selectIncubator(String type, Predicate<String> methods) throws IOException {
        Path mobile = Path.of("src", "main", "resources", "META-INF", "mobile");
        Set<String> files;
        try (Stream<Path> walk = Files.walk(mobile)) {
            files = walk.filter(Files::isRegularFile).map(file -> mobile.relativize(file).toString().replace('\\', '/')).collect(Collectors.toSet());
        }
        SequencedMap<String, MobileMetadataSelection.ClassPathEntry> classPath = new LinkedHashMap<>();
        classPath.put("incubator.jar", new MobileMetadataSelection.ClassPathEntry(MobileMetadata.parse("incubator.jar!META-INF/mobile/mobile-metadata.json",
                Files.readAllBytes(mobile.resolve("mobile-metadata.json"))), files));
        return new MobileMetadataSelection(classPath, name -> load(name) != null, IncubatorMetadataSelectionTest::methodExists, type::equals, methods);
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
