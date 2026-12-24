package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.glass.ui.Clipboard;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.word.PointerBase;

import java.util.HashMap;

/**
 * Connects the JavaFX clipboard to the clipboard of Android, because Monocle keeps copied content inside the app. Text
 * that JavaFX copies goes to Android through DalvikClipboard. JavaFX reads back its content with all formats as long as
 * the clip in Android is still that copy. After a copy in an EditText or another app, JavaFX only reads the text of the
 * new clip. Copying content without text leaves the Android clip unchanged.
 * <p>
 * There is no JVM test of this bridge, only the device check.
 *
 * @author Florian Enner
 * @since 31 Oct 2026
 */
@Platforms(Platform.ANDROID.class)
final class AndroidClipboard {

    // Called on the FX thread by SystemClipboard in Glass, which keeps the content to read back while JavaFX owns the
    // clip
    static void push(HashMap<String, Object> content) {
        if (content.get(Clipboard.TEXT_TYPE) instanceof String text) {
            char[] chars = text.toCharArray();
            try (PinnedObject pinned = PinnedObject.create(chars)) {
                ownedStamp = set0(pinned.addressOfArrayElement(0), chars.length);
            }
        } else {
            ownedStamp = stamp0();
        }
        owner = true;
    }

    static boolean isOwner() {
        return owner && stamp0() == ownedStamp;
    }

    static Object pop(String mimeType) {
        return Clipboard.TEXT_TYPE.equals(mimeType) ? readText() : null;
    }

    static String[] getMimeTypes() {
        return hasText0() != 0 ? new String[]{Clipboard.TEXT_TYPE} : new String[0];
    }

    // Reads the clip a second time if it is longer than the first guess
    private static String readText() {
        int capacity = 4096;
        while (true) {
            char[] chars = new char[capacity];
            int length;
            try (PinnedObject pinned = PinnedObject.create(chars)) {
                length = text0(pinned.addressOfArrayElement(0), capacity);
            }
            if (length < 0) {
                return null;
            }
            if (length > capacity) {
                capacity = length;
                continue;
            }
            return new String(chars, 0, length);
        }
    }

    // mobilefx_host.c
    @CFunction("mobilefx_host_clipboard_set_text")
    private static native long set0(PointerBase chars, int length);

    @CFunction("mobilefx_host_clipboard_stamp")
    private static native long stamp0();

    @CFunction("mobilefx_host_clipboard_has_text")
    private static native int hasText0();

    @CFunction("mobilefx_host_clipboard_get_text")
    private static native int text0(PointerBase chars, int capacity);

    private AndroidClipboard() {
    }

    // FX thread only: whether JavaFX set the content last, and the timestamp of the Android clip at that time
    private static boolean owner;
    private static long ownedStamp;

}

@Platforms(Platform.ANDROID.class)
@TargetClass(className = "com.sun.glass.ui.monocle.MonocleSystemClipboard")
final class Target_com_sun_glass_ui_monocle_MonocleSystemClipboard {

    @Substitute
    boolean isOwner() {
        return AndroidClipboard.isOwner();
    }

    @Substitute
    void pushToSystem(HashMap<String, Object> cacheData, int supportedActions) {
        AndroidClipboard.push(cacheData);
    }

    @Substitute
    Object popFromSystem(String mimeType) {
        return AndroidClipboard.pop(mimeType);
    }

    @Substitute
    String[] mimesFromSystem() {
        return AndroidClipboard.getMimeTypes();
    }

}
