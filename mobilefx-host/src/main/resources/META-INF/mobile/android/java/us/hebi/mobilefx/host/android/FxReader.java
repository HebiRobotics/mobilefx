package us.hebi.mobilefx.host.android;

import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import us.hebi.mobile.platform.android.MobileNativeViews;

/**
 * The nodes of the JavaFX scene that the image sent, as virtual views of the surface: TalkBack reads them,
 * moves its focus over them by swipes and touch, and its double tap runs the node's action in the image.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class FxReader extends AccessibilityNodeProvider {

    FxReader(FxActivity activity) {
        this.activity = activity;
    }

    void readerObserve() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                final AccessibilityManager manager = (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
                manager.addTouchExplorationStateChangeListener(new AccessibilityManager.TouchExplorationStateChangeListener() {
                    @Override
                    public void onTouchExplorationStateChanged(boolean enabled) {
                        readerOn = enabled;
                        if (!enabled) {
                            // no tree follows, so the platform's views of the last one are let go now
                            adopt(Collections.<ReaderElement>emptyList());
                        }
                        FxActivity.nativeReader(enabled);
                    }
                });
                readerOn = manager.isTouchExplorationEnabled();
                FxActivity.nativeReader(readerOn);
            }
        });
    }

    void readerTree(final String encoded) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                take(encoded);
            }
        });
    }

    void take(String encoded) {
        List<ReaderElement> taken = new ArrayList<ReaderElement>();
        String pane = null;
        for (String line : encoded.split("\n")) {
            String[] fields = line.split("\t", -1);
            if (fields.length >= 9) {
                taken.add(new ReaderElement(fields));
            } else if (fields.length == 2 && fields[0].equals("pane")) {
                pane = fields[1];
            }
        }
        ReaderElement before = find(focused);
        List<ReaderElement> previous = elements;
        elements = taken;
        ReaderElement after = find(focused);
        if (after == null) {
            focused = HOST_VIEW_ID;
        }
        adopt(taken);
        send(HOST_VIEW_ID, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE);
        // a new sheet, dialog, menu or page, whose title TalkBack says as Compose's pane appears
        if (pane != null && Build.VERSION.SDK_INT >= 28 && readerOn && activity.view.getParent() != null) {
            AccessibilityEvent event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
            event.setPackageName(activity.getPackageName());
            event.setSource(activity.view);
            event.setClassName(activity.view.getClass().getName());
            event.setContentChangeTypes(AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED);
            event.getText().add(pane);
            activity.view.getParent().requestSendAccessibilityEvent(activity.view, event);
        }
        // TalkBack says the new state of the node it is on, as for a native switch
        if (before != null && after != null && (before.flags != after.flags || !before.value.equals(after.value))) {
            send(focused, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.CONTENT_CHANGE_TYPE_STATE_DESCRIPTION);
        }
        // a live region that appeared, e.g. a snackbar's message, which TalkBack says as the new text of a live TextView
        for (ReaderElement element : taken) {
            boolean appeared = (element.flags & READER_LIVE) != 0;
            for (ReaderElement old : previous) {
                appeared &= old.id != element.id;
            }
            if (appeared) {
                send(element.id, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT);
            }
        }
    }

    // also without TalkBack, while the image keeps its tree going for a check
    boolean hasElements() {
        return !elements.isEmpty();
    }

    private ReaderElement find(int id) {
        for (ReaderElement element : elements) {
            if (element.id == id) {
                return element;
            }
        }
        return null;
    }

    // The smallest one that holds the place, a menu's row over its full-screen "Dismiss popup", of equal ones
    // the last, which lies on top
    int at(float x, float y) {
        ReaderElement found = elementAt(x, y);
        return found == null || found.kind == KIND_NATIVE ? HOST_VIEW_ID : found.id;
    }

    // The platform's own view that at() finds there, which gets the exploring finger itself, null for none
    View nativeAt(float x, float y) {
        ReaderElement found = elementAt(x, y);
        return found == null || found.kind != KIND_NATIVE ? null : nativeView(found);
    }

    private ReaderElement elementAt(float x, float y) {
        ReaderElement found = null;
        for (int i = elements.size() - 1; i >= 0; i--) {
            ReaderElement element = elements.get(i);
            if (x >= element.x * activity.density && x < (element.x + element.width) * activity.density
                    && y >= element.y * activity.density && y < (element.y + element.height) * activity.density
                    && (found == null || element.width * element.height < found.width * found.height)) {
                found = element;
            }
        }
        return found;
    }

    private static View nativeView(ReaderElement element) {
        return MobileNativeViews.get(Integer.parseInt(element.value));
    }

    // The platform's views of the tree name the surface as their parent, where TalkBack finds them, and one
    // without content of its own, a video or a camera's preview, says its label. A view of the app's own
    // delegate keeps it
    private void adopt(List<ReaderElement> taken) {
        Map<View, NativeDelegate> kept = new HashMap<View, NativeDelegate>();
        for (ReaderElement element : taken) {
            View view = element.kind == KIND_NATIVE ? nativeView(element) : null;
            if (view == null) {
                continue;
            }
            NativeDelegate delegate = adopted.remove(view);
            if (delegate == null) {
                if (Build.VERSION.SDK_INT >= 29 && view.getAccessibilityDelegate() != null) {
                    continue;
                }
                delegate = new NativeDelegate();
                view.setAccessibilityDelegate(delegate);
            }
            delegate.label = hasContent(view) ? "" : element.label;
            if (!delegate.label.isEmpty()) {
                view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            }
            kept.put(view, delegate);
        }
        for (View dropped : adopted.keySet()) {
            dropped.setAccessibilityDelegate(null);
        }
        adopted = kept;
    }

    // A web page's or a map's content is read by TalkBack itself, a video's or a preview's surface has none
    private static boolean hasContent(View view) {
        if (view.getAccessibilityNodeProvider() != null) {
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.isImportantForAccessibility() || hasContent(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    void hover(int id) {
        if (id == hovered) {
            return;
        }
        int left = hovered;
        hovered = id;
        if (id != HOST_VIEW_ID) {
            send(id, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER, 0);
        }
        if (left != HOST_VIEW_ID) {
            send(left, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT, 0);
        }
    }

    @Override
    public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
        View view = activity.view;
        float density = activity.density;
        if (id == HOST_VIEW_ID) {
            AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(view);
            view.onInitializeAccessibilityNodeInfo(info);
            for (ReaderElement element : elements) {
                View nativeView = element.kind == KIND_NATIVE ? nativeView(element) : null;
                if (nativeView != null) {
                    info.addChild(nativeView);
                } else if (element.kind != KIND_NATIVE) {
                    info.addChild(view, element.id);
                }
            }
            return info;
        }
        ReaderElement element = find(id);
        if (element == null || element.kind == KIND_NATIVE) {
            return null;
        }
        AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(view, id);
        info.setPackageName(activity.getPackageName());
        info.setParent(view);
        info.setClassName(element.className());
        boolean selected = (element.flags & READER_SELECTED) != 0;
        if (element.kind == KIND_TEXT_FIELD) {
            info.setText(element.value);
            info.setHintText(element.label);
            info.setEditable(true);
            info.setFocusable(true);
            info.setFocused((element.flags & READER_FOCUSED) != 0);
        } else {
            info.setText(element.label);
        }
        if (element.kind == KIND_SWITCH || element.kind == KIND_TOGGLE_BUTTON || element.kind == KIND_CHECK_BOX) {
            info.setCheckable(true);
            info.setChecked(selected);
            if (Build.VERSION.SDK_INT >= 30) {
                info.setStateDescription(element.kind == KIND_SWITCH || element.kind == KIND_TOGGLE_BUTTON
                        ? (selected ? "On" : "Off") : (selected ? "Checked" : "Not checked"));
            }
        } else if (element.kind == KIND_RADIO_BUTTON) {
            info.setCheckable(true);
            info.setChecked(selected);
        } else {
            info.setSelected(selected);
        }
        // as Compose's delegate, which leaves out the actions of a disabled node, so TalkBack says "disabled"
        boolean enabled = (element.flags & READER_DISABLED) == 0;
        if ((element.kind == KIND_SLIDER || element.kind == KIND_SPINNER) && enabled) {
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        }
        if (element.kind == KIND_SLIDER || element.kind == KIND_SPINNER || element.kind == KIND_PROGRESS) {
            // the value as the state description, as Compose's Slider and ProgressIndicator, and TalkBack says
            // "Volume, 40%, seek control"
            if (Build.VERSION.SDK_INT >= 30) {
                info.setStateDescription(element.value.isEmpty() ? null : element.value);
            } else {
                info.setText(element.labelAndValue());
            }
        }
        if (element.kind != KIND_TEXT && element.kind != KIND_PROGRESS && enabled) {
            info.setClickable(true);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
        }
        info.setEnabled(enabled);
        if (Build.VERSION.SDK_INT >= 28) {
            info.setHeading((element.flags & READER_HEADING) != 0);
        }
        // Compose's snackbar is a polite live region
        if ((element.flags & READER_LIVE) != 0) {
            info.setLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
        info.setVisibleToUser(true);
        info.setImportantForAccessibility(true);
        info.setScreenReaderFocusable(true);
        info.setAccessibilityFocused(id == focused);
        info.addAction(id == focused ? AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                : AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS);
        Rect bounds = new Rect(Math.round(element.x * density), Math.round(element.y * density),
                Math.round((element.x + element.width) * density), Math.round((element.y + element.height) * density));
        info.setBoundsInParent(bounds);
        int[] origin = new int[2];
        view.getLocationOnScreen(origin);
        bounds.offset(origin[0], origin[1]);
        info.setBoundsInScreen(bounds);
        return info;
    }

    @Override
    public boolean performAction(int id, int action, Bundle arguments) {
        if (id == HOST_VIEW_ID) {
            return activity.view.performAccessibilityAction(action, arguments);
        }
        ReaderElement element = find(id);
        if (element == null || element.kind == KIND_NATIVE) {
            return false;
        }
        boolean enabled = (element.flags & READER_DISABLED) == 0;
        switch (action) {
            case AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS:
                if (focused == id) {
                    return false;
                }
                if (focused != HOST_VIEW_ID) {
                    send(focused, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED, 0);
                }
                focused = id;
                activity.view.invalidate();
                send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED, 0);
                return true;
            case AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS:
                if (focused != id) {
                    return false;
                }
                focused = HOST_VIEW_ID;
                activity.view.invalidate();
                send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED, 0);
                return true;
            case AccessibilityNodeInfo.ACTION_CLICK:
                if (!enabled) {
                    return false;
                }
                FxActivity.nativeReaderAction(id, READER_ACTIVATE);
                send(id, AccessibilityEvent.TYPE_VIEW_CLICKED, 0);
                return true;
            case AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:
                if (!enabled) {
                    return false;
                }
                FxActivity.nativeReaderAction(id, READER_INCREMENT);
                return true;
            case AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:
                if (!enabled) {
                    return false;
                }
                FxActivity.nativeReaderAction(id, READER_DECREMENT);
                return true;
            default:
                return false;
        }
    }

    private void send(int id, int type, int changes) {
        View view = activity.view;
        if (!readerOn || view.getParent() == null) {
            return;
        }
        AccessibilityEvent event = AccessibilityEvent.obtain(type);
        event.setPackageName(activity.getPackageName());
        if (id == HOST_VIEW_ID) {
            event.setSource(view);
            event.setClassName(view.getClass().getName());
        } else {
            ReaderElement element = find(id);
            event.setSource(view, id);
            if (element != null) {
                event.setClassName(element.className());
                event.getText().add(element.kind == KIND_TEXT_FIELD ? element.value : element.label);
                event.setChecked((element.flags & READER_SELECTED) != 0);
                event.setEnabled((element.flags & READER_DISABLED) == 0);
            }
        }
        if (changes != 0) {
            event.setContentChangeTypes(changes);
        }
        view.getParent().requestSendAccessibilityEvent(view, event);
    }

    // A line of ScreenReader's tree in the image: id, kind, flags, x, y, width, height in dp, label and value
    private static final class ReaderElement {

        ReaderElement(String[] fields) {
            id = Integer.parseInt(fields[0]);
            kind = Integer.parseInt(fields[1]);
            flags = Integer.parseInt(fields[2]);
            x = Float.parseFloat(fields[3]);
            y = Float.parseFloat(fields[4]);
            width = Float.parseFloat(fields[5]);
            height = Float.parseFloat(fields[6]);
            label = fields[7];
            value = fields[8];
        }

        // "Volume, 40%" below API 30, which has no state description, without the comma of a part that is empty,
        // e.g. an unnamed slider's
        String labelAndValue() {
            return label.isEmpty() ? value : value.isEmpty() ? label : label + ", " + value;
        }

        // What TalkBack names the role by
        String className() {
            switch (kind) {
                case KIND_SWITCH: return "android.widget.Switch";
                case KIND_TOGGLE_BUTTON: return "android.widget.ToggleButton";
                case KIND_CHECK_BOX: return "android.widget.CheckBox";
                case KIND_RADIO_BUTTON: return "android.widget.RadioButton";
                case KIND_TEXT_FIELD: return "android.widget.EditText";
                case KIND_TEXT: return "android.widget.TextView";
                case KIND_SLIDER: return "android.widget.SeekBar";
                case KIND_POPUP_BUTTON: return "android.widget.Spinner";
                case KIND_LIST_ITEM: return "android.view.View";
                case KIND_SPINNER: return "android.widget.NumberPicker";
                case KIND_PROGRESS: return "android.widget.ProgressBar";
                default: return "android.widget.Button";
            }
        }

        final int id;
        final int kind;
        final int flags;
        final float x;
        final float y;
        final float width;
        final float height;
        final String label;
        final String value;

    }

    private final class NativeDelegate extends View.AccessibilityDelegate {

        @Override
        public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setParent(activity.view);
            if (!label.isEmpty()) {
                info.setContentDescription(label);
            }
        }

        String label = "";

    }

    private final FxActivity activity;
    static boolean readerOn; // UI thread only, TalkBack explores by touch

    // UI thread only
    private List<ReaderElement> elements = new ArrayList<ReaderElement>();
    private int focused = HOST_VIEW_ID; // the element with TalkBack's focus
    private int hovered = HOST_VIEW_ID; // under the exploring finger
    private Map<View, NativeDelegate> adopted = new HashMap<View, NativeDelegate>(); // the platform's views of the tree

    // AccessibleTree in the image: Kind by its order, the flags and ScreenReader's actions
    private static final int KIND_SWITCH = 1;
    private static final int KIND_TOGGLE_BUTTON = 2;
    private static final int KIND_CHECK_BOX = 3;
    private static final int KIND_RADIO_BUTTON = 4;
    private static final int KIND_TEXT_FIELD = 5;
    private static final int KIND_TEXT = 6;
    private static final int KIND_LIST_ITEM = 7;
    private static final int KIND_SLIDER = 9;
    private static final int KIND_POPUP_BUTTON = 11;
    private static final int KIND_SPINNER = 12;
    private static final int KIND_PROGRESS = 13;
    private static final int KIND_NATIVE = 14;
    private static final int READER_DISABLED = 1;
    private static final int READER_SELECTED = 1 << 1;
    private static final int READER_FOCUSED = 1 << 2;
    private static final int READER_HEADING = 1 << 6;
    private static final int READER_LIVE = 1 << 7;
    private static final int READER_ACTIVATE = 0;
    private static final int READER_INCREMENT = 1;
    private static final int READER_DECREMENT = 2;

}
