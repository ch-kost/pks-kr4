package ru.mirea.surveys.android.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class EncryptedTokenStore {
    private static final String ALIAS = "pks.surveys.refresh.aes.v1";
    private static final String ENTRY = "encrypted_refresh";
    private final SharedPreferences preferences;

    public EncryptedTokenStore(Context context) {
        preferences = context.getSharedPreferences("survey_session", Context.MODE_PRIVATE);
    }

    private SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(ALIAS, null);
        if (existing != null) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return generator.generateKey();
    }

    public void save(String token) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            String value = encode(cipher.getIV()) + "." +
                    encode(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)));
            if (!preferences.edit().putString(ENTRY, value).commit()) {
                throw new IOException("Не удалось сохранить сессию");
            }
        } catch (GeneralSecurityException e) {
            throw new IOException("Не удалось зашифровать сессию", e);
        }
    }

    public String load() {
        String value = preferences.getString(ENTRY, null);
        if (value == null) return null;
        try {
            String[] parts = value.split("\\.", 2);
            if (parts.length != 2) throw new IllegalArgumentException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(),
                    new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)),
                    StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            clear();
            return null;
        }
    }

    // The logout task returns only after the encrypted entry is removed from disk.
    @android.annotation.SuppressLint("ApplySharedPref")
    public void clear() {
        preferences.edit().remove(ENTRY).commit();
    }

    private static String encode(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }
}
