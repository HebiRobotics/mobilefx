package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.web.WebPermission.*;

/**
 * Permission requests reach the handler once, are answered at most once and map to Android's runtime permissions
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebPermissionTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void createEngine() {
        FxTestToolkit.runAndWait(() -> {
            view = new WebView(1001);
            engine = view.getEngine();
        });
    }

    @Test
    public void kindsFollowTheMask() {
        assertEquals(Set.of(), WebPermissions.toPermissions(0));
        assertEquals(Set.of(CAMERA), WebPermissions.toPermissions(1));
        assertEquals(Set.of(MICROPHONE), WebPermissions.toPermissions(2));
        assertEquals(Set.of(CAMERA, MICROPHONE), WebPermissions.toPermissions(3));
        assertEquals(Set.of(LOCATION), WebPermissions.toPermissions(4));
        assertEquals(Set.of(CAMERA, MICROPHONE, LOCATION), WebPermissions.toPermissions(7 | 8));
    }

    @Test
    public void androidNamesIncludeBothLocations() {
        assertArrayEquals(new String[]{"android.permission.CAMERA", "android.permission.RECORD_AUDIO"},
                WebPermissions.toAndroidNames(EnumSet.of(CAMERA, MICROPHONE)));
        assertArrayEquals(new String[]{"android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"},
                WebPermissions.toAndroidNames(EnumSet.of(LOCATION)));
    }

    @Test
    public void coarseCountsForLocationAlone() {
        var granted = PermissionStatus.GRANTED;
        var denied = PermissionStatus.DENIED;
        assertTrue(WebPermissions.isGranted(granted, denied, Set.of(CAMERA, MICROPHONE)));
        assertFalse(WebPermissions.isGranted(denied, granted, Set.of(CAMERA)));
        assertTrue(WebPermissions.isGranted(denied, granted, Set.of(LOCATION)));
        assertFalse(WebPermissions.isGranted(PermissionStatus.BLOCKED, denied, Set.of(LOCATION)));
        assertFalse(WebPermissions.isGranted(denied, granted, Set.of(CAMERA, LOCATION)));
    }

    @FxTest
    public void handlerSeesOriginAndKinds() {
        var events = new ArrayList<WebPermissionEvent>();
        view.setOnPermissionRequest(events::add);
        engine.handlePermissionRequested(1, "https://example.com", 3);
        assertEquals(1, events.size());
        assertSame(WebPermissionEvent.PERMISSION_REQUEST, events.get(0).getEventType());
        assertSame(view, events.get(0).getSource());
        assertEquals("https://example.com", events.get(0).getOrigin());
        assertEquals(Set.of(CAMERA, MICROPHONE), events.get(0).getPermissions());
        assertNotNull(events.get(0).toString());
        events.get(0).grant();
    }

    @FxTest
    public void secondAnswerDoesNothing() {
        var answers = new ArrayList<Boolean>();
        var event = new WebPermissionEvent(view, WebPermissionEvent.PERMISSION_REQUEST, "https://example.com",
                Set.of(LOCATION), answers::add);
        event.deny();
        event.grant();
        ((WebPermissionEvent) event.copyFor(view, null)).grant();
        assertEquals(List.of(false), answers);
    }

    @Test
    public void answersOffTheFxThreadFail() {
        var event = new WebPermissionEvent(view, WebPermissionEvent.PERMISSION_REQUEST, "https://example.com",
                Set.of(CAMERA), answer -> fail());
        assertThrows(IllegalStateException.class, event::grant);
    }

    @FxTest
    public void missingHandlerOrClosedEngineAnswersAtOnce() {
        engine.handlePermissionRequested(1, "https://example.com", 1);
        var events = new ArrayList<WebPermissionEvent>();
        view.setOnPermissionRequest(events::add);
        view.close();
        engine.handlePermissionRequested(2, "https://example.com", 1);
        assertEquals(List.of(), events);
    }

    @FxTest
    public void throwingHandlerIsReported() {
        var thread = Thread.currentThread();
        var previous = thread.getUncaughtExceptionHandler();
        var reported = new ArrayList<Throwable>();
        thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
        try {
            var failure = new IllegalStateException("handler");
            var events = new ArrayList<WebPermissionEvent>();
            view.setOnPermissionRequest(event -> {
                events.add(event);
                throw failure;
            });
            engine.handlePermissionRequested(1, "https://example.com", 4);
            assertEquals(List.of(failure), reported);
            events.get(0).grant();
        } finally {
            thread.setUncaughtExceptionHandler(previous);
        }
    }

    private WebView view;
    private WebEngine engine;

}
