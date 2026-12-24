package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CShortPointer;
import org.graalvm.word.PointerBase;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.InputTraits.ContentType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Autofill for a whole form on Android, such as a login. A form contains the fields with a content type on the page,
 * sheet, or dialog of the focused field. The host reports the fields to the autofill service as virtual views of the
 * single app view. A saved username and password can then be filled in together, and the service can offer to save what
 * was typed.
 * <p>
 * TextInput passes each node that receives the focus. Values from the service go into the fields. The form is committed
 * when Enter is pressed in the last field and when the form leaves the scene. iOS does not need this class.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class AutofillForm {

    // Has to be sent before the state and keyboard of the node, so the host treats the node as a field of the form. A
    // node without a content type empties the form in the host. The listener stays on the pane of the last form, so
    // this form is still committed when the pane leaves the scene
    static void sendForm(Node focused) {
        if (MobilePlatform.isIos()) {
            return;
        }
        form = collectFields(focused);
        if (!form.isEmpty()) {
            moveListenerTo(findPane(focused));
        }
        send(encode(form, focused));
    }

    // The nodes in the pane of the focused node that take text and have a content type, in the order of the scene.
    // Empty if the focused node has no content type
    static List<Node> collectFields(Node focused) {
        List<Node> fields = new ArrayList<>();
        if (getEffectiveContentType(focused) != null) {
            collect(findPane(focused), fields);
        }
        return fields;
    }

    private static void collect(Node at, List<Node> fields) {
        if (!at.isVisible() || at.isDisabled()) {
            return;
        }
        if (TextInput.getEditableText(at) != null) {
            if (getEffectiveContentType(at) != null) {
                fields.add(at);
            }
        } else if (at instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, fields);
            }
        }
    }

    // The page, sheet, or dialog that a screen reader announces as a pane, otherwise the root of the scene
    static Node findPane(Node node) {
        Node pane = AccessibleTree.findPane(node);
        if (pane != null) {
            return pane;
        }
        Node root = node;
        while (root.getParent() != null) {
            root = root.getParent();
        }
        return root;
    }

    private static ContentType getEffectiveContentType(Node node) {
        return TextInput.getEffectiveContentType(node, TextInput.getEffectiveKeyboardType(node));
    }

    // One field per line: id, content type, 1 for the focused one, x, y, width, height [screen px], and the text.
    // Backslashes and line breaks in the text are escaped
    static String encode(List<Node> form, Node focused) {
        StringBuilder out = new StringBuilder();
        for (Node field : form) {
            Bounds bounds = field.localToScreen(field.getBoundsInLocal());
            if (bounds == null) {
                bounds = new BoundingBox(0, 0, 0, 0);
            }
            String text = TextInput.getEditableText(field).getText();
            out.append(AccessibleTree.getId(field)).append('\t').append(TextInput.toCode(getEffectiveContentType(field)))
                    .append('\t').append(field == focused ? 1 : 0)
                    .append('\t').append(String.format(Locale.ROOT, "%.1f\t%.1f\t%.1f\t%.1f",
                            bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight()))
                    .append('\t').append(escape(text == null ? "" : text)).append('\n');
        }
        return out.toString();
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\n", "\\n");
    }

    // Replaces the text of the field with the value from the service and puts the caret at the end. TextInput sends the
    // new state of the focused field like after any other change
    static void fill(int id, String value) {
        for (Node field : form) {
            if (AccessibleTree.getId(field) == id) {
                EditableText text = field.getScene() == null ? null : TextInput.getEditableText(field);
                if (text != null) {
                    String now = text.getText();
                    text.replace(0, now == null ? 0 : now.length(), value, "");
                    text.select(value.length(), value.length());
                }
                return;
            }
        }
    }

    // Enter submits the form in the last field, but starts a new line in a text area
    static void commitIfLastField(Node node) {
        if (!form.isEmpty() && form.getLast() == node && !TextInput.isMultiLine(node)) {
            commit0();
        }
    }

    private static void moveListenerTo(Node pane) {
        if (pane == watched) {
            return;
        }
        if (watched != null) {
            watched.sceneProperty().removeListener(LEFT);
        }
        watched = pane;
        pane.sceneProperty().addListener(LEFT);
    }

    // Called when the shell went to another page or back, or when a sheet or dialog closed
    private static void commitIfPaneLeft() {
        if (watched != null && watched.getScene() == null) {
            watched.sceneProperty().removeListener(LEFT);
            watched = null;
            form = List.of();
            commit0();
        }
    }

    private static void send(String encoded) {
        if (!MobilePlatform.isAndroid()) {
            if (jvmForms != null) {
                jvmForms.accept(encoded);
            }
            return;
        }
        // a pinned array needs at least one element to have an address, and an empty form has to be sent too
        char[] chars = encoded.isEmpty() ? new char[1] : encoded.toCharArray();
        try (PinnedObject pinned = PinnedObject.create(chars)) {
            setAutofillForm0(pinned.addressOfArrayElement(0), encoded.length());
        }
    }

    // On Android's main thread
    @CEntryPoint(name = "mobilefx_host_autofilled")
    static void onAutofilled(IsolateThread thread, int id, CShortPointer chars, int length) {
        char[] copy = new char[length];
        for (int i = 0; i < length; i++) {
            copy[i] = (char) chars.read(i);
        }
        String value = new String(copy);
        Platform.runLater(() -> fill(id, value));
    }

    private AutofillForm() {
    }

    private static final InvalidationListener LEFT = observable -> commitIfPaneLeft();

    // FX thread only
    private static List<Node> form = List.of(); // the last form sent to the host
    private static Node watched; // the pane of the last form that had fields
    static Consumer<String> jvmForms; // receives the encoded forms in tests, since the JVM has no host
    static Runnable jvmCommits;

    // ================== NATIVE SECTION ==================

    // UTF-16, the encoded fields
    private static void setAutofillForm0(PointerBase chars, int length) {
        MobileNatives.requireLinked();
    }

    // The form was submitted or removed, so the service may offer to save the values
    private static void commit0() {
        MobileNatives.requireLinked();
        if (jvmCommits != null) {
            jvmCommits.run();
        }
    }

}

// see META-INF/mobile/native/android/mobilefx_host.c
@Platforms(ANDROID.class)
@TargetClass(AutofillForm.class)
final class AutofillFormSubstitutions {

    @Substitute
    @CFunction("mobilefx_host_autofill_form")
    private static native void setAutofillForm0(PointerBase chars, int length);

    @Substitute
    @CFunction("mobilefx_host_autofill_commit")
    private static native void commit0();

}
