/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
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
 * JavaFX's system clipboard on Android, which Monocle kept inside the app. The text JavaFX copies goes to Android's
 * clipboard through FxClipboard in Dalvik, and while Android's clip is still that copy JavaFX reads back its own
 * content with all of its formats. After a copy elsewhere, in an EditText or another app, it reads Android's clip as
 * text only. Content without text leaves Android's clip as it was. There is no JVM test of this bridge, only the
 * device check.
 *
 * @author Florian Enner
 * @since 31 Oct 2026
 */
@Platforms(Platform.ANDROID.class)
final class AndroidClipboard {

    // From glass's SystemClipboard on the FX thread, which keeps the content to read back while JavaFX owns the clip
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
        return Clipboard.TEXT_TYPE.equals(mimeType) ? text() : null;
    }

    static String[] mimeTypes() {
        return hasText0() != 0 ? new String[]{Clipboard.TEXT_TYPE} : new String[0];
    }

    // Reads the clip a second time when it is longer than the first guess
    private static String text() {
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
    @CFunction("mobilefx_host_clipboard_set")
    private static native long set0(PointerBase chars, int length);

    @CFunction("mobilefx_host_clipboard_stamp")
    private static native long stamp0();

    @CFunction("mobilefx_host_clipboard_has_text")
    private static native int hasText0();

    @CFunction("mobilefx_host_clipboard_text")
    private static native int text0(PointerBase chars, int capacity);

    private AndroidClipboard() {
    }

    // FX thread only: JavaFX set the content last, when Android's clip had this timestamp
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
        return AndroidClipboard.mimeTypes();
    }

}
