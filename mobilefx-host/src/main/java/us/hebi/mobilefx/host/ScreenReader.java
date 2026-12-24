package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.word.PointerBase;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobilefx.host.AccessibleTree.Element;

import java.util.List;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;

/**
 * Passes the {@link AccessibleTree} of the showing windows to VoiceOver and TalkBack while the system's screen reader
 * runs, and runs the actions the reader requests on an element. The host reports when the reader starts and stops,
 * and only then are the scenes watched. After a pulse that laid them out, the tree is built again a moment later,
 * and sent when it changed. One call in MobileFxLauncher.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class ScreenReader {

    // The host's reports come once the toolkit runs, after the first window
    static void install() {
        Window.getWindows().addListener(new ListChangeListener<>() {
            @Override
            public void onChanged(Change<? extends Window> change) {
                Window.getWindows().removeListener(this);
                startReaderReports0();
            }
        });
    }

    private static void start() {
        if (timer != null) {
            return;
        }
        timer = new Timer("screen-reader", true);
        Window.getWindows().addListener(windowsChanged);
        Window.getWindows().forEach(ScreenReader::addListeners);
        scheduleUpdate();
    }

    private static void stop() {
        if (timer == null) {
            return;
        }
        send("");
        timer.cancel();
        timer = null;
        Window.getWindows().removeListener(windowsChanged);
        for (Window window : Window.getWindows()) {
            if (window.getScene() != null && window.getScene().getProperties().remove(ScreenReader.class) != null) {
                window.getScene().removePostLayoutPulseListener(PULSE);
            }
        }
        scheduled = false;
        last = "";
        lastPane = 0;
    }

    // Window.getWindows() adds a window each time it shows. A new scene of a window is taken at the next change of
    // the windows
    private static void addListeners(Window window) {
        Scene scene = window.getScene();
        if (scene != null && scene.getProperties().putIfAbsent(ScreenReader.class, PULSE) == null) {
            scene.addPostLayoutPulseListener(PULSE);
        }
    }

    // Not on the pulse itself, so an animation builds a tree a few times a second, not in every frame
    private static void scheduleUpdate() {
        if (scheduled || timer == null) {
            return;
        }
        scheduled = true;
        timer.schedule(new TimerTask() {
            @Override
            public void run() {
                Platform.runLater(ScreenReader::update);
            }
        }, DELAY_MILLIS);
    }

    private static void update() {
        scheduled = false;
        if (timer == null) {
            return;
        }
        List<Element> elements = tree.build();
        String encoded = encode(elements);
        if (!encoded.equals(last)) {
            last = encoded;
            send(describePane(elements) + encoded);
        }
    }

    // One element per line: id, kind, flags, x, y, width, height [screen px], label, value, the id of the scroller (0
    // for none), the index of a list row, and the row count of the list (both -1 for any other element). Tabs and line
    // breaks in the texts become spaces. The update method adds the line of describePane before the elements
    static String encode(List<Element> elements) {
        StringBuilder out = new StringBuilder();
        for (Element element : elements) {
            Bounds bounds = element.bounds();
            out.append(element.id()).append('\t').append(element.kind().ordinal()).append('\t').append(element.flags())
                    .append('\t').append(String.format(Locale.ROOT, "%.1f\t%.1f\t%.1f\t%.1f",
                            bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight()))
                    .append('\t').append(clean(element.label())).append('\t').append(clean(element.value()))
                    .append('\t').append(element.scroller() == null ? 0 : AccessibleTree.getId(element.scroller()))
                    .append('\t').append(element.index()).append('\t').append(element.count()).append('\n');
        }
        return out.toString();
    }

    // A line with "pane", a tab, and the title. It is only sent if the first element is in a different pane than in the
    // last tree, e.g. because a sheet opened or the shell went to another page. TalkBack reads the title like for a new
    // pane in Compose, and both readers move to the first element. The hosts recognize the line by the two fields.
    static String describePane(List<Element> elements) {
        Node pane = elements.isEmpty() ? null : AccessibleTree.findPane(elements.getFirst().node());
        int id = pane == null ? 0 : AccessibleTree.getId(pane);
        boolean changed = id != 0 && id != lastPane;
        lastPane = id;
        if (!changed) {
            return "";
        }
        Object title = pane.queryAccessibleAttribute(AccessibleAttribute.TEXT);
        return "pane\t" + clean(title == null ? "" : title.toString()) + "\n";
    }

    private static String clean(String text) {
        return text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    private static void send(String encoded) {
        // the empty tree too, for which a pinned array of no elements has no address
        char[] chars = encoded.isEmpty() ? new char[1] : encoded.toCharArray();
        try (PinnedObject pinned = PinnedObject.create(chars)) {
            setReaderTree0(pinned.addressOfArrayElement(0), encoded.length());
        }
    }

    private static void runAction(int id, int action) {
        Element element = tree.getElement(id);
        if (element == null || element.node().getScene() == null) {
            return;
        }
        switch (action) {
            case INCREMENT -> AccessibleTree.increment(element.node());
            case DECREMENT -> AccessibleTree.decrement(element.node());
            case SCROLL_FORWARD -> AccessibleTree.scrollForward(element);
            case SCROLL_BACKWARD -> AccessibleTree.scrollBackward(element);
            case ESCAPE -> AccessibleTree.escape(element.node());
            default -> AccessibleTree.activate(element.node(), element.kind());
        }
    }

    // -Dmobilefx.screenReader=true keeps the tree going without a reader, for an element check with
    // XCUITest, Accessibility Inspector or uiautomator
    @CEntryPoint(name = "mobilefx_host_reader")
    static void onReader(IsolateThread thread, int on) {
        Platform.runLater(() -> {
            if (on != 0 || FORCED) {
                start();
            } else {
                stop();
            }
        });
    }

    // iOS asks on the FX thread, which is its main thread, and reads the element again when the call returns, so the
    // tree goes out at once
    @CEntryPoint(name = "mobilefx_host_reader_action")
    static void onReaderAction(IsolateThread thread, int id, int action) {
        if (Platform.isFxApplicationThread()) {
            runAction(id, action);
            update();
        } else {
            Platform.runLater(() -> runAction(id, action));
        }
    }

    private ScreenReader() {
    }

    private static final int INCREMENT = 1; // mobilefx_host.m and FxActivity, 0 activates
    private static final int DECREMENT = 2;
    private static final int SCROLL_FORWARD = 3; // of the element's scroller, not sent by the hosts yet
    private static final int SCROLL_BACKWARD = 4;
    private static final int ESCAPE = 5; // mobilefx_host.m, VoiceOver's two-finger scrub on any element
    private static final long DELAY_MILLIS = 100;
    private static final boolean FORCED = Boolean.getBoolean("mobilefx.screenReader");
    private static final Runnable PULSE = ScreenReader::scheduleUpdate;
    private static final ListChangeListener<Window> windowsChanged = change -> {
        while (change.next()) {
            change.getAddedSubList().forEach(ScreenReader::addListeners);
        }
    };

    // FX thread only
    private static final AccessibleTree tree = new AccessibleTree();
    private static Timer timer; // while the reader runs
    private static boolean scheduled;
    private static String last = "";
    private static int lastPane; // of the first element of the last tree sent, 0 for none

    // ================== NATIVE SECTION ==================

    // The host reports whether the reader is running now, and then every change
    private static void startReaderReports0() {
        MobileNatives.requireLinked();
    }

    // UTF-16, the encoded elements
    private static void setReaderTree0(PointerBase chars, int length) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobilefx_host.c and ios/mobilefx_host.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(ScreenReader.class)
final class ScreenReaderSubstitutions {

    @Substitute
    @CFunction("mobilefx_host_reader_observe")
    private static native void startReaderReports0();

    @Substitute
    @CFunction("mobilefx_host_reader_tree")
    private static native void setReaderTree0(PointerBase chars, int length);

}
