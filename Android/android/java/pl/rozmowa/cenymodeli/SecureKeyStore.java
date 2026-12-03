package pl.rozmowa.cenymodeli;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Przechowuje klucz Unlid zaszyfrowany kluczem z Android Keystore. */
public final class SecureKeyStore {
    private static final String TAG = "CenyModeliAI";
    private static final String PREFS = "settings";
    private static final String KEY_ENC = "unlid_api_key_enc";
    private static final String KEY_PLAIN = "unlid_api_key";
    private static final String ALIAS = "unlid_api_key_wrap";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private SecureKeyStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void save(Context context, String value) {
        String key = value == null ? "" : value.trim();
        if (key.isEmpty()) {
            clear(context);
            return;
        }
        try {
            prefs(context).edit()
                    .putString(KEY_ENC, encrypt(key))
                    .remove(KEY_PLAIN)
                    .apply();
        } catch (Exception exc) {
            Log.e(TAG, "Nie można zapisać klucza Unlid", exc);
        }
    }

    public static String load(Context context) {
        SharedPreferences preferences = prefs(context);
        String legacy = preferences.getString(KEY_PLAIN, "");
        if (legacy != null && !legacy.isEmpty()) {
            save(context, legacy);
            preferences.edit().remove(KEY_PLAIN).apply();
        }
        String encoded = preferences.getString(KEY_ENC, "");
        if (encoded == null || encoded.isEmpty()) {
            return "";
        }
        try {
            return decrypt(encoded);
        } catch (Exception exc) {
            Log.e(TAG, "Nie można odczytać klucza Unlid", exc);
            return "";
        }
    }

    public static boolean hasKey(Context context) {
        return !load(context).isEmpty();
    }

    public static void clear(Context context) {
        prefs(context).edit().remove(KEY_ENC).remove(KEY_PLAIN).apply();
        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (keyStore.containsAlias(ALIAS)) {
                keyStore.deleteEntry(ALIAS);
            }
        } catch (Exception exc) {
            Log.w(TAG, "Nie można usunąć klucza Keystore", exc);
        }
    }

    private static String encrypt(String value) throws Exception {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey());
        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":"
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
    }

    private static String decrypt(String encoded) throws Exception {
        String[] parts = encoded.split(":", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Nieprawidłowy format");
        }
        byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
        byte[] encrypted = Base64.decode(parts[1], Base64.NO_WRAP);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private static SecretKey secretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (keyStore.containsAlias(ALIAS)) {
            return (SecretKey) keyStore.getKey(ALIAS, null);
        }
        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }
}
