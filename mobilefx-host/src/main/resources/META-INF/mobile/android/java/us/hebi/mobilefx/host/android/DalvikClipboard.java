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
final class DalvikClipboard {

    // The new clip's timestamp, as TextView copies
    static long setText(Context context, String text) {
        getClipboard(context).setPrimaryClip(ClipData.newPlainText(null, text));
        return getTimestamp(context);
    }

    // When the clip was copied, or 0 if there is none. Also 0 while the app has no focus, since Android 10 and later
    // then hide the clipboard. stamp and hasText only read the description of the clip, since Android 12 shows a toast
    // when an app reads the clip itself
    static long getTimestamp(Context context) {
        ClipDescription description = getClipboard(context).getPrimaryClipDescription();
        return description == null ? 0 : description.getTimestamp();
    }

    static boolean hasText(Context context) {
        ClipDescription description = getClipboard(context).getPrimaryClipDescription();
        return description != null && description.hasMimeType("text/*");
    }

    // The first item as text, the same way as TextView pastes it. Null if there is none
    static String getText(Context context) {
        ClipData clip = getClipboard(context).getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            return null;
        }
        CharSequence text = clip.getItemAt(0).coerceToText(context);
        return text == null ? null : text.toString();
    }

    private static ClipboardManager getClipboard(Context context) {
        return (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    private DalvikClipboard() {
    }

}
