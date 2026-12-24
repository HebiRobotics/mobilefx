package us.hebi.mobile.securestorage.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.util.Arrays;

/**
 * The Android calls of MobileSecureStorage. The image calls them through JNI (mobile_secure_storage.c) from any thread.
 * <p>
 * Each value is encrypted with AES-GCM and a 256-bit key that never leaves the AndroidKeyStore. The name of the value
 * is the associated data, so an encrypted value can't be moved to another name. The IV and the ciphertext are stored
 * together as Base64 in a private SharedPreferences file. The names of the values are not encrypted.
 * <p>
 * This follows the Keystore docs, because EncryptedSharedPreferences of androidx is deprecated.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public final class DalvikSecureStorage {

    // null if there is none or it cannot be decrypted. A value sealed by another key is dropped
    static byte[] get(Context context, String key) {
        String stored = getPreferences(context).getString(key, null);
        if (stored == null) {
            return null;
        }
        try {
            byte[] sealed = Base64.decode(stored, Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), new GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES));
            cipher.updateAAD(key.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(sealed, IV_BYTES, sealed.length - IV_BYTES);
        } catch (AEADBadTagException | IllegalArgumentException e) {
            Log.e(TAG, "dropped " + key + ", which the Keystore key does not open", e);
            getPreferences(context).edit().remove(key).apply();
            return null;
        } catch (GeneralSecurityException e) {
            Log.e(TAG, "could not decrypt " + key, e);
            return null;
        }
    }

    // false if it could not be encrypted
    static boolean put(Context context, String key, byte[] value) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey()); // the Keystore picks a random IV
            cipher.updateAAD(key.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(value);
            byte[] sealed = Arrays.copyOf(cipher.getIV(), IV_BYTES + encrypted.length);
            System.arraycopy(encrypted, 0, sealed, IV_BYTES, encrypted.length);
            getPreferences(context).edit().putString(key, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply();
            return true;
        } catch (GeneralSecurityException e) {
            Log.e(TAG, "could not encrypt " + key, e);
            return false;
        }
    }

    static void remove(Context context, String key) {
        getPreferences(context).edit().remove(key).apply();
    }

    static void clear(Context context) {
        getPreferences(context).edit().clear().apply();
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

    private static synchronized SecretKey getOrCreateSecretKey() throws GeneralSecurityException {
        try {
            KeyStore keyStore = KeyStore.getInstance(KEY_STORE);
            keyStore.load(null);
            Key key = keyStore.getKey(NAME, null);
            if (key instanceof SecretKey) {
                return (SecretKey) key;
            }
        } catch (IOException e) {
            throw new GeneralSecurityException("could not load the " + KEY_STORE, e);
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEY_STORE);
        generator.init(new KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }

    private static SharedPreferences getPreferences(Context context) {
        return context.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    private DalvikSecureStorage() {
    }

    private static final String NAME = "mobile-secure-storage"; // the alias of the key and the name of the file
    private static final String KEY_STORE = "AndroidKeyStore";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String TAG = "mobile-secure-storage";

}
