package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.testing.FxTester;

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
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void createEngine() {
        FxTester.runAndWait(() -> {
            view = new WebView(1001);
            engine = view.engine();
        });
    }

    @Test
    public void kindsFollowTheMask() {
        assertEquals(Set.of(), WebPermissions.kindsOf(0));
        assertEquals(Set.of(CAMERA), WebPermissions.kindsOf(1));
        assertEquals(Set.of(MICROPHONE), WebPermissions.kindsOf(2));
        assertEquals(Set.of(CAMERA, MICROPHONE), WebPermissions.kindsOf(3));
        assertEquals(Set.of(LOCATION), WebPermissions.kindsOf(4));
        assertEquals(Set.of(CAMERA, MICROPHONE, LOCATION), WebPermissions.kindsOf(7 | 8));
    }

    @Test
    public void androidNamesIncludeBothLocations() {
        assertArrayEquals(new String[]{"android.permission.CAMERA", "android.permission.RECORD_AUDIO"},
                WebPermissions.androidNames(EnumSet.of(CAMERA, MICROPHONE)));
        assertArrayEquals(new String[]{"android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"},
                WebPermissions.androidNames(EnumSet.of(LOCATION)));
    }

    @Test
    public void coarseCountsForLocationAlone() {
        var granted = PermissionStatus.GRANTED;
        var denied = PermissionStatus.DENIED;
        assertTrue(WebPermissions.granted(granted, denied, Set.of(CAMERA, MICROPHONE)));
        assertFalse(WebPermissions.granted(denied, granted, Set.of(CAMERA)));
        assertTrue(WebPermissions.granted(denied, granted, Set.of(LOCATION)));
        assertFalse(WebPermissions.granted(PermissionStatus.BLOCKED, denied, Set.of(LOCATION)));
        assertFalse(WebPermissions.granted(denied, granted, Set.of(CAMERA, LOCATION)));
    }

    @Test
    public void handlerSeesOriginAndKinds() {
        FxTester.runAndWait(() -> {
            var events = new ArrayList<WebPermissionEvent>();
            view.setOnPermissionRequest(events::add);
            engine.permissionRequested(1, "https://example.com", 3);
            assertEquals(1, events.size());
            assertSame(WebPermissionEvent.PERMISSION_REQUEST, events.get(0).getEventType());
            assertSame(view, events.get(0).getSource());
            assertEquals("https://example.com", events.get(0).getOrigin());
            assertEquals(Set.of(CAMERA, MICROPHONE), events.get(0).getPermissions());
            assertNotNull(events.get(0).toString());
            events.get(0).grant();
        });
    }

    @Test
    public void secondAnswerDoesNothing() {
        FxTester.runAndWait(() -> {
            var answers = new ArrayList<Boolean>();
            var event = new WebPermissionEvent(view, WebPermissionEvent.PERMISSION_REQUEST, "https://example.com",
                    Set.of(LOCATION), answers::add);
            event.deny();
            event.grant();
            ((WebPermissionEvent) event.copyFor(view, null)).grant();
            assertEquals(List.of(false), answers);
        });
    }

    @Test
    public void answersOffTheFxThreadFail() {
        var event = new WebPermissionEvent(view, WebPermissionEvent.PERMISSION_REQUEST, "https://example.com",
                Set.of(CAMERA), answer -> fail());
        assertThrows(IllegalStateException.class, event::grant);
    }

    @Test
    public void missingHandlerOrClosedEngineAnswersAtOnce() {
        FxTester.runAndWait(() -> {
            engine.permissionRequested(1, "https://example.com", 1);
            var events = new ArrayList<WebPermissionEvent>();
            view.setOnPermissionRequest(events::add);
            view.close();
            engine.permissionRequested(2, "https://example.com", 1);
            assertEquals(List.of(), events);
        });
    }

    @Test
    public void throwingHandlerIsReported() {
        FxTester.runAndWait(() -> {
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
                engine.permissionRequested(1, "https://example.com", 4);
                assertEquals(List.of(failure), reported);
                events.get(0).grant();
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    private WebView view;
    private WebEngine engine;

}
