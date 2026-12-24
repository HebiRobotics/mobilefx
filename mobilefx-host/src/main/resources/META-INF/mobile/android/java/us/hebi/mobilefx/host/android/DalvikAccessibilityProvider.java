package us.hebi.mobilefx.host.android;

import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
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
 * Shows the JavaFX nodes that the image sent as virtual views of the surface. TalkBack can read them and move the focus
 * with swipes and touch. A double tap runs the action of the node in the image.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class DalvikAccessibilityProvider extends AccessibilityNodeProvider {

    DalvikAccessibilityProvider(FxActivity activity) {
        this.activity = activity;
    }

    void startReaderReports() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                final AccessibilityManager manager = (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
                manager.addTouchExplorationStateChangeListener(new AccessibilityManager.TouchExplorationStateChangeListener() {
                    @Override
                    public void onTouchExplorationStateChanged(boolean enabled) {
                        readerOn = enabled;
                        if (!enabled) {
                            // no other tree follows, so release the platform views of the last one
                            attachNativeViews(Collections.<ReaderElement>emptyList());
                        }
                        FxActivity.nativeReader(enabled);
                    }
                });
                readerOn = manager.isTouchExplorationEnabled();
                FxActivity.nativeReader(readerOn);
            }
        });
    }

    void setReaderTree(final String encoded) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                setElements(encoded);
            }
        });
    }

    void setElements(String encoded) {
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
        ReaderElement before = findElement(focused);
        List<ReaderElement> previous = elements;
        elements = taken;
        ReaderElement after = findElement(focused);
        if (after == null) {
            focused = HOST_VIEW_ID;
        }
        attachNativeViews(taken);
        send(HOST_VIEW_ID, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE);
        // a new sheet, dialog, menu, or page. TalkBack reads the title like for a new pane in Compose
        if (pane != null && Build.VERSION.SDK_INT >= 28 && readerOn && activity.view.getParent() != null) {
            AccessibilityEvent event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
            event.setPackageName(activity.getPackageName());
            event.setSource(activity.view);
            event.setClassName(activity.view.getClass().getName());
            event.setContentChangeTypes(AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED);
            event.getText().add(pane);
            activity.view.getParent().requestSendAccessibilityEvent(activity.view, event);
        }
        // TalkBack reads the new state of the focused element, like for a native switch
        if (before != null && after != null && (before.flags != after.flags || !before.value.equals(after.value))) {
            send(focused, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.CONTENT_CHANGE_TYPE_STATE_DESCRIPTION);
        }
        // a new live region, e.g. the message of a snackbar. TalkBack reads it like new text in a live TextView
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

    // Can be true without TalkBack, because the image can keep the tree active for a check
    boolean hasElements() {
        return !elements.isEmpty();
    }

    private ReaderElement findElement(int id) {
        for (ReaderElement element : elements) {
            if (element.id == id) {
                return element;
            }
        }
        return null;
    }

    // The id of the smallest element at the point, so a row in a menu wins over the full-screen "Dismiss popup" behind
    // it. If elements have the same size, the last one wins because it is on top
    int findIdAt(float x, float y) {
        ReaderElement found = findElementAt(x, y);
        return found == null || found.kind == KIND_NATIVE ? HOST_VIEW_ID : found.id;
    }

    // The platform view at the point, which handles the exploring finger itself. Null if there is none
    View findNativeViewAt(float x, float y) {
        ReaderElement found = findElementAt(x, y);
        return found == null || found.kind != KIND_NATIVE ? null : getNativeView(found);
    }

    private ReaderElement findElementAt(float x, float y) {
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

    private static View getNativeView(ReaderElement element) {
        return MobileNativeViews.get(Integer.parseInt(element.value));
    }

    // Sets the surface as the parent of the platform views in the tree, so TalkBack can find them. A view without the
    // flag for native content, e.g. a video or a camera preview, gets the label of the element. If the app already set
    // a delegate on the view, the delegate stays and the label is not used
    private void attachNativeViews(List<ReaderElement> taken) {
        Map<View, NativeDelegate> kept = new HashMap<View, NativeDelegate>();
        for (ReaderElement element : taken) {
            View view = element.kind == KIND_NATIVE ? getNativeView(element) : null;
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
            String label = (element.flags & READER_NATIVE_CONTENT) != 0 ? "" : element.label;
            if (!label.isEmpty()) {
                view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            } else if (!delegate.label.isEmpty()) {
                view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            }
            delegate.label = label;
            kept.put(view, delegate);
        }
        for (View dropped : adopted.keySet()) {
            dropped.setAccessibilityDelegate(null);
        }
        adopted = kept;
    }

    void setHovered(int id) {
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
                View nativeView = element.kind == KIND_NATIVE ? getNativeView(element) : null;
                if (nativeView != null) {
                    info.addChild(nativeView);
                } else if (element.kind != KIND_NATIVE) {
                    info.addChild(view, element.id);
                }
            }
            return info;
        }
        ReaderElement element = findElement(id);
        if (element == null || element.kind == KIND_NATIVE) {
            return null;
        }
        AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(view, id);
        info.setPackageName(activity.getPackageName());
        info.setParent(view);
        info.setClassName(element.getClassName());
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
        // like Compose, which removes the actions of a disabled node, so TalkBack reads "disabled"
        boolean enabled = (element.flags & READER_DISABLED) == 0;
        if ((element.kind == KIND_SLIDER || element.kind == KIND_SPINNER) && enabled) {
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        }
        if (element.kind == KIND_SLIDER || element.kind == KIND_SPINNER || element.kind == KIND_PROGRESS) {
            // the value is the state description, like for Slider and ProgressIndicator in Compose. TalkBack reads
            // "Volume, 40%, seek control"
            if (Build.VERSION.SDK_INT >= 30) {
                info.setStateDescription(element.value.isEmpty() ? null : element.value);
            } else {
                info.setText(element.getLabelAndValue());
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
        // same as the snackbar in Compose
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
        ReaderElement element = findElement(id);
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
            ReaderElement element = findElement(id);
            event.setSource(view, id);
            if (element != null) {
                event.setClassName(element.getClassName());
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

    // A line in the tree of ScreenReader in the image: id, kind, flags, x, y, width, height [dp], label, and value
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

        // "Volume, 40%" for Android 10 and older, which have no state description. There is no comma if a part is
        // empty, e.g. for a slider without a name
        String getLabelAndValue() {
            return label.isEmpty() ? value : value.isEmpty() ? label : label + ", " + value;
        }

        // The class name that TalkBack uses to announce the role
        String getClassName() {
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
    private int hovered = HOST_VIEW_ID; // the element under the exploring finger
    private Map<View, NativeDelegate> adopted = new HashMap<View, NativeDelegate>(); // the platform views in the tree

    // same values as the order of AccessibleTree.Kind, the flags in AccessibleTree, and the actions of ScreenReader in
    // the image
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
    private static final int READER_NATIVE_CONTENT = 1 << 8;
    private static final int READER_ACTIVATE = 0;
    private static final int READER_INCREMENT = 1;
    private static final int READER_DECREMENT = 2;

}
