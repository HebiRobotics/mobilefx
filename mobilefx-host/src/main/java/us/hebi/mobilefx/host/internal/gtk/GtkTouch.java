package us.hebi.mobilefx.host.internal.gtk;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.glass.events.KeyEvent;
import com.sun.glass.events.MouseEvent;
import com.sun.glass.events.TouchEvent;
import com.sun.glass.ui.Application;
import com.sun.glass.ui.View;
import com.sun.glass.ui.Window;
import org.graalvm.nativeimage.CurrentIsolate;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.StackValue;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.function.CLibrary;
import org.graalvm.nativeimage.c.type.CIntPointer;
import org.graalvm.word.Pointer;
import org.graalvm.word.PointerBase;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Adds multi-touch to glass on GTK in desktop Linux images. Glass does not select touch on its windows
 * (GDK_FILTERED_EVENTS_MASK in glass_general.h), so X turns the touchscreen into one pointer. A hook of glass_evloop.h
 * selects touch on each mapped window, in GDK and in X. It passes the touches to the view as glass does on Windows, and
 * adds mouse events for the first touch as MouseInputSynthesizer does in Monocle. The JVM keeps the single pointer.
 * <p>
 * Glass calls the hook only for enabled windows, so a window that is mapped while a modal window disables it gets no
 * touch.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class GtkTouch {

    /**
     * Asks quantum for touch and its gestures, as on the phones. Has to be called before the launch.
     */
    public static void setTouchProperties() {
        if (isGtkImage()) {
            System.setProperty("com.sun.javafx.touch", "true");
            System.setProperty("com.sun.javafx.gestures.zoom", "true");
            System.setProperty("com.sun.javafx.gestures.rotate", "true");
            System.setProperty("com.sun.javafx.gestures.scroll", "true");
        }
    }

    /**
     * Installs the hook. Has to be called on the FX thread before the first window is mapped. Glass calls the hook on
     * the same thread.
     */
    public static void install() {
        if (isGtkImage()) {
            install0();
        }
    }

    static boolean isGlassWindow(long xid) {
        return findView(xid) != null;
    }

    // The type is a glass TouchEvent type, and the id is the GDK sequence. A canceled touch is released without a click
    static void sendTouchEvent(int type, long xid, long id, int x, int y, int xAbs, int yAbs, int modifiers, boolean canceled) {
        Point point = points.get(id);
        if (type == TouchEvent.TOUCH_PRESSED) {
            View view = findView(xid);
            if (view == null) {
                return;
            }
            point = new Point(view);
            if (points.isEmpty()) {
                primary = point;
            }
            points.put(id, point);
        } else if (point == null) {
            return;
        }
        point.x = x;
        point.y = y;
        point.xAbs = xAbs;
        point.yAbs = yAbs;

        View view = point.view;
        int count = 0;
        for (Point other : points.values()) {
            if (other.view == view) {
                count++;
            }
        }
        view.notifyBeginTouchEvent(modifiers, true, count);
        for (var entry : points.entrySet()) {
            Point other = entry.getValue();
            if (other.view == view) {
                int otherType = other == point ? type : TouchEvent.TOUCH_STILL;
                view.notifyNextTouchEvent(otherType, entry.getKey(), other.x, other.y, other.xAbs, other.yAbs);
            }
        }
        view.notifyEndTouchEvent();
        if (type == TouchEvent.TOUCH_RELEASED) {
            points.remove(id);
        }

        if (point == primary) {
            int pressed = modifiers | KeyEvent.MODIFIER_BUTTON_PRIMARY;
            switch (type) {
                case TouchEvent.TOUCH_PRESSED -> {
                    sendMouseEvent(point, MouseEvent.ENTER, MouseEvent.BUTTON_NONE, modifiers);
                    sendMouseEvent(point, MouseEvent.DOWN, MouseEvent.BUTTON_LEFT, pressed);
                }
                case TouchEvent.TOUCH_MOVED -> sendMouseEvent(point, MouseEvent.DRAG, MouseEvent.BUTTON_LEFT, pressed);
                default -> {
                    if (canceled) {
                        point.xAbs -= point.x + 1;
                        point.yAbs -= point.y + 1;
                        point.x = -1;
                        point.y = -1;
                        sendMouseEvent(point, MouseEvent.DRAG, MouseEvent.BUTTON_LEFT, pressed);
                    }
                    sendMouseEvent(point, MouseEvent.UP, MouseEvent.BUTTON_LEFT, modifiers);
                    sendMouseEvent(point, MouseEvent.EXIT, MouseEvent.BUTTON_NONE, modifiers);
                    primary = null;
                }
            }
        }
    }

    private static void sendMouseEvent(Point point, int type, int button, int modifiers) {
        View.EventHandler handler = point.view.getEventHandler();
        if (handler != null) {
            handler.handleMouseEvent(point.view, System.nanoTime(), type, button,
                    point.x, point.y, point.xAbs, point.yAbs, modifiers, false, true);
        }
    }

    private static View findView(long xid) {
        for (Window window : Window.getWindows()) {
            if (window.getNativeWindow() == xid) {
                return window.getView();
            }
        }
        return null;
    }

    // As in Platform.determinePlatform of Glass, which is package-private and picks GTK on Linux unless told otherwise
    private static boolean isGtkImage() {
        String glass = System.getProperty("glass.platform");
        return isInLinuxImage() && (glass == null || glass.equals("gtk") || glass.equals("linux"));
    }

    // True only in desktop Linux images, see Target_us_hebi_mobilefx_host_internal_gtk_GtkTouch. The JVM can't call
    // ImageInfo.inImageRuntimeCode without the provided nativeimage jar, so this is used instead
    private static boolean isInLinuxImage() {
        return false;
    }

    private static void install0() {
    }

    private GtkTouch() {
    }

    private static final class Point {

        Point(View view) {
            this.view = view;
        }

        final View view;
        int x, y, xAbs, yAbs;

    }

    // FX thread only
    private static final Map<Long, Point> points = new LinkedHashMap<>();
    private static Point primary;

}

// Not used in Android images. They are Linux as well, but ANDROID_AARCH64 is not a LINUX_AARCH64
@Platforms({Platform.LINUX_AMD64.class, Platform.LINUX_AARCH64.class})
@TargetClass(GtkTouch.class)
final class Target_us_hebi_mobilefx_host_internal_gtk_GtkTouch {

    @Substitute
    private static boolean isInLinuxImage() {
        return true;
    }

    @Substitute
    private static void install0() {
        GtkEvents.install();
    }

}

// GdkEvent offsets and values of GTK 3.24 on LP64 (gdkevents.h)
@Platforms({Platform.LINUX_AMD64.class, Platform.LINUX_AARCH64.class})
@CLibrary("Xi")
final class GtkEvents {

    static void install() {
        glassEvloopHookAdd(HOOK.getFunctionPointer(), CurrentIsolate.getCurrentThread());
    }

    // Called by process_events in GlassApplication.cpp before its switch, which drops touch. Runs on the thread that
    // installed the hook
    @CEntryPoint
    static void hook(Pointer event, IsolateThread thread) {
        try {
            int type = event.readInt(0);
            if (type == GDK_MAP) {
                Pointer window = event.readWord(ANY_WINDOW);
                long xid = gdkX11WindowGetXid(window);
                if (GtkTouch.isGlassWindow(xid)) {
                    gdkWindowSetEvents(window, gdkWindowGetEvents(window) | GDK_TOUCH_MASK);
                    selectTouch(window, xid);
                }
            } else if (type >= GDK_TOUCH_BEGIN && type <= GDK_TOUCH_CANCEL) {
                int touchType = switch (type) {
                    case GDK_TOUCH_BEGIN -> TouchEvent.TOUCH_PRESSED;
                    case GDK_TOUCH_UPDATE -> TouchEvent.TOUCH_MOVED;
                    default -> TouchEvent.TOUCH_RELEASED;
                };
                GtkTouch.sendTouchEvent(touchType,
                        gdkX11WindowGetXid(event.readWord(TOUCH_WINDOW)),
                        event.readLong(TOUCH_SEQUENCE),
                        (int) event.readDouble(TOUCH_X),
                        (int) event.readDouble(TOUCH_Y),
                        (int) event.readDouble(TOUCH_X_ROOT),
                        (int) event.readDouble(TOUCH_Y_ROOT),
                        gdkModifierMaskToGlass(event.readInt(TOUCH_STATE) & ~GDK_BUTTONS_MASK),
                        type == GDK_TOUCH_CANCEL);
            }
        } catch (Throwable t) {
            Application.reportException(t);
        }
    }

    // GDK leaves touch out of the XI selection of the window (GTK 3.24.49 on Xwayland), so it is added to that
    // selection
    private static void selectTouch(Pointer window, long xid) {
        Pointer display = gdkX11DisplayGetXdisplay(gdkWindowGetDisplay(window));
        CIntPointer count = StackValue.get(CIntPointer.class);
        Pointer bits = StackValue.get(XI_MASK_BYTES);
        Pointer select = StackValue.get(XI_EVENT_MASK_SIZE);
        Pointer masks = xiGetSelectedEvents(display, xid, count);
        if (masks.isNull()) {
            return;
        }
        for (int i = 0; i < count.read(); i++) {
            Pointer mask = masks.add(i * XI_EVENT_MASK_SIZE);
            if (mask.readInt(0) == XI_ALL_MASTER_DEVICES) {
                Pointer selected = mask.readWord(8);
                int length = Math.min(mask.readInt(4), XI_MASK_BYTES);
                for (int b = 0; b < XI_MASK_BYTES; b++) {
                    bits.writeByte(b, b < length ? selected.readByte(b) : 0);
                }
                bits.writeByte(XI_TOUCH_BYTE, (byte) (bits.readByte(XI_TOUCH_BYTE) | XI_TOUCH_BITS));
                select.writeInt(0, XI_ALL_MASTER_DEVICES);
                select.writeInt(4, XI_MASK_BYTES);
                select.writeWord(8, bits);
                xiSelectEvents(display, xid, select, 1);
            }
        }
        xFree(masks);
    }

    // glass_evloop.h, C++ without extern "C"
    @CFunction("_Z21glass_evloop_hook_addPFvP9_GdkEventPvES1_")
    private static native PointerBase glassEvloopHookAdd(CFunctionPointer hook, PointerBase data);

    // glass_key.cpp
    @CFunction("gdk_modifier_mask_to_glass")
    private static native int gdkModifierMaskToGlass(int state);

    @CFunction("gdk_window_get_events")
    private static native int gdkWindowGetEvents(Pointer window);

    @CFunction("gdk_window_set_events")
    private static native void gdkWindowSetEvents(Pointer window, int events);

    @CFunction("gdk_x11_window_get_xid")
    private static native long gdkX11WindowGetXid(Pointer window);

    @CFunction("gdk_window_get_display")
    private static native Pointer gdkWindowGetDisplay(Pointer window);

    @CFunction("gdk_x11_display_get_xdisplay")
    private static native Pointer gdkX11DisplayGetXdisplay(Pointer display);

    @CFunction("XIGetSelectedEvents")
    private static native Pointer xiGetSelectedEvents(Pointer display, long window, CIntPointer count);

    @CFunction("XISelectEvents")
    private static native int xiSelectEvents(Pointer display, long window, Pointer masks, int count);

    @CFunction("XFree")
    private static native int xFree(Pointer data);

    private GtkEvents() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> HOOK = CEntryPointLiteral.create(GtkEvents.class, "hook",
            Pointer.class, IsolateThread.class);

    private static final int GDK_MAP = 14;
    private static final int GDK_TOUCH_BEGIN = 37;
    private static final int GDK_TOUCH_UPDATE = 38;
    private static final int GDK_TOUCH_CANCEL = 40;
    private static final int GDK_TOUCH_MASK = 1 << 22;
    private static final int GDK_BUTTONS_MASK = 0x1f00;

    // XInput2.h: XIEventMask is {int deviceid; int mask_len; unsigned char *mask}, XI_TouchBegin..End are bits 18-20
    private static final int XI_ALL_MASTER_DEVICES = 1;
    private static final int XI_EVENT_MASK_SIZE = 16;
    private static final int XI_MASK_BYTES = 8;
    private static final int XI_TOUCH_BYTE = 2;
    private static final int XI_TOUCH_BITS = 0x1c;

    private static final int ANY_WINDOW = 8;
    private static final int TOUCH_WINDOW = 8;
    private static final int TOUCH_X = 24;
    private static final int TOUCH_Y = 32;
    private static final int TOUCH_STATE = 48;
    private static final int TOUCH_SEQUENCE = 56;
    private static final int TOUCH_X_ROOT = 80;
    private static final int TOUCH_Y_ROOT = 88;

}
