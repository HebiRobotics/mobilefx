/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.android;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;

/**
 * Android's clipboard as plain text for AndroidClipboard in the image, JavaFX's system clipboard. Called with the
 * application Context from the FX thread, when JavaFX copies, pastes or asks what it could paste.
 *
 * @author Florian Enner
 * @since 31 Oct 2026
 */
final class FxClipboard {

    // The new clip's timestamp, as TextView copies
    static long setText(Context context, String text) {
        clipboard(context).setPrimaryClip(ClipData.newPlainText(null, text));
        return stamp(context);
    }

    // When the clip was copied, 0 for none and while the app has no focus, which Android 10 hides the clipboard from.
    // It and hasText read only the clip's description, which unlike the clip Android 12 does not show a paste toast for
    static long stamp(Context context) {
        ClipDescription description = clipboard(context).getPrimaryClipDescription();
        return description == null ? 0 : description.getTimestamp();
    }

    static boolean hasText(Context context) {
        ClipDescription description = clipboard(context).getPrimaryClipDescription();
        return description != null && description.hasMimeType("text/*");
    }

    // The first item as text, as TextView pastes it, null for none
    static String text(Context context) {
        ClipData clip = clipboard(context).getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            return null;
        }
        CharSequence text = clip.getItemAt(0).coerceToText(context);
        return text == null ? null : text.toString();
    }

    private static ClipboardManager clipboard(Context context) {
        return (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    private FxClipboard() {
    }

}
