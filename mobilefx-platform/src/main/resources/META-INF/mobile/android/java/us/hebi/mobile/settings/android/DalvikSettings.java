package us.hebi.mobile.settings.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * The SharedPreferences calls of MobileSettings. The image calls them through JNI (mobile_settings.c) from any thread.
 * The file is the default one of the app, which PreferenceManager would open as well. A put applies immediately and is
 * written to disk in the background. Android has no type for doubles, so a double is stored as decimal text.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public final class DalvikSettings {

    // the codes of MobileSettings.kind0
    static int getKind(Context context, String key) {
        Object value = getPreferences(context).getAll().get(key);
        if (value == null) {
            return 0;
        } else if (value instanceof String) {
            return 1;
        } else if (value instanceof Boolean) {
            return 2;
        } else if (value instanceof Integer || value instanceof Long) {
            return 3;
        } else if (value instanceof Float) {
            return 4;
        }
        return 5; // a string set
    }

    // UTF-8, null if the key holds no string
    static byte[] getString(Context context, String key) {
        Object value = getPreferences(context).getAll().get(key);
        return value instanceof String ? ((String) value).getBytes(StandardCharsets.UTF_8) : null;
    }

    static boolean getBoolean(Context context, String key) {
        return Boolean.TRUE.equals(getPreferences(context).getAll().get(key));
    }

    static long getLong(Context context, String key) {
        Object value = getPreferences(context).getAll().get(key);
        return value instanceof Number ? ((Number) value).longValue() : 0;
    }

    static double getDouble(Context context, String key) {
        Object value = getPreferences(context).getAll().get(key);
        return value instanceof Number ? ((Number) value).doubleValue() : 0;
    }

    static void putString(Context context, String key, String value) {
        getPreferences(context).edit().putString(key, value).apply();
    }

    static void putBoolean(Context context, String key, boolean value) {
        getPreferences(context).edit().putBoolean(key, value).apply();
    }

    static void putLong(Context context, String key, long value) {
        getPreferences(context).edit().putLong(key, value).apply();
    }

    static void putDouble(Context context, String key, double value) {
        getPreferences(context).edit().putString(key, Double.toString(value)).apply();
    }

    static void remove(Context context, String key) {
        getPreferences(context).edit().remove(key).apply();
    }

    static void clear(Context context) {
        getPreferences(context).edit().clear().apply();
    }

    // commit also waits for earlier applies, since both use the same writer thread
    static void flush(Context context) {
        getPreferences(context).edit().commit();
    }

    // The keys in UTF-8, each ended by a 0
    static byte[] getKeys(Context context) {
        ByteArrayOutputStream keys = new ByteArrayOutputStream();
        for (String key : getPreferences(context).getAll().keySet()) {
            byte[] bytes = key.getBytes(StandardCharsets.UTF_8);
            keys.write(bytes, 0, bytes.length);
            keys.write(0);
        }
        return keys.toByteArray();
    }

    private static SharedPreferences getPreferences(Context context) {
        return context.getSharedPreferences(context.getPackageName() + "_preferences", Context.MODE_PRIVATE);
    }

    private DalvikSettings() {
    }

}
