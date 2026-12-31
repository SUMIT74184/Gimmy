package com.gimmy.player.account;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONException;
import org.json.JSONObject;

/** Keeps the session encrypted with a key that Android's keystore never lets out of the phone. */
final class SessionStore {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "gimmy-session";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int IV = 12;
    private final SharedPreferences preferences;

    SessionStore(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    void save(Session session) {
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] content = cipher.doFinal(session.json().toString().getBytes(StandardCharsets.UTF_8));
            byte[] stored = Arrays.copyOf(cipher.getIV(), IV + content.length);
            System.arraycopy(content, 0, stored, IV, content.length);
            preferences.edit().putString("session", Base64.getEncoder().encodeToString(stored)).commit();
        } catch (GeneralSecurityException | IOException | JSONException failed) {
            throw new IllegalStateException("The session could not be saved", failed);
        }
    }

    /** Returns null when nobody is signed in, or when Android discarded the key and the session with it. */
    Session load() {
        String saved = preferences.getString("session", null);
        if (saved == null) return null;
        try {
            byte[] stored = Base64.getDecoder().decode(saved);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, stored, 0, IV));
            return Session.saved(new JSONObject(new String(
                    cipher.doFinal(stored, IV, stored.length - IV), StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException | IOException | JSONException | IllegalArgumentException unreadable) {
            return null;
        }
    }

    private static SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(KEYSTORE);
        store.load(null);
        if (store.getKey(ALIAS, null) instanceof SecretKey key) return key;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return generator.generateKey();
    }
}
