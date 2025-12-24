package com.smartfuel.service.security;

import android.content.Context;
import android.util.Base64;

import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.sqlite.models.Configuration;

import java.nio.charset.StandardCharsets;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;

public class SecureConfigStore {

    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "DMG_LOCAL_KEY";

    private final Context context;
    private final IConfigurationRepository configRepo;

    public SecureConfigStore(Context context, IConfigurationRepository configRepo) {
        this.context = context;
        this.configRepo = configRepo;
        ensureKey();
    }

    private void ensureKey() {
        try {
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            if (!ks.containsAlias(KEY_ALIAS)) {
                KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true)
                        .setKeySize(256)
                        .build();
                KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
                kg.init(spec);
                kg.generateKey();
            }
        } catch (Exception e) {
            // If key init fails, we won't persist encrypted entries.
        }
    }

    private SecretKey getKey() throws Exception {
        KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
        ks.load(null);
        return ((KeyStore.SecretKeyEntry) ks.getEntry(KEY_ALIAS, null)).getSecretKey();
    }

    public static class EncResult {
        public final String ivB64;
        public final String ctB64;
        public EncResult(String ivB64, String ctB64) { this.ivB64 = ivB64; this.ctB64 = ctB64; }
    }

    public EncResult encryptString(String plain) throws Exception {
        if (plain == null) plain = "";
        SecretKey key = getKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] iv = cipher.getIV();
        byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        return new EncResult(Base64.encodeToString(iv, Base64.NO_WRAP), Base64.encodeToString(ct, Base64.NO_WRAP));
    }

    public void storeEncrypted(String prefix, String value) {
        try {
            EncResult enc = encryptString(value);
            // Store as two configs: <prefix>.iv and <prefix>.ct (base64 strings)
            configRepo.addConfiguration(new Configuration(prefix + ".iv", enc.ivB64));
            configRepo.addConfiguration(new Configuration(prefix + ".ct", enc.ctB64));
        } catch (Exception e) {
            // Best-effort: do not crash service start if encryption fails
        }
    }
    public String decryptString(String prefix) {
        try {
            Configuration ivCfg = configRepo.getConfigurationByName(prefix + ".iv");
            Configuration ctCfg = configRepo.getConfigurationByName(prefix + ".ct");
            if (ivCfg == null || ctCfg == null) return null;
            SecretKey key = getKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            byte[] iv = Base64.decode(ivCfg.getValue(), Base64.NO_WRAP);
            byte[] ct = Base64.decode(ctCfg.getValue(), Base64.NO_WRAP);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            byte[] plain = cipher.doFinal(ct);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    public void deleteEncrypted(String prefix) {
        try {
            // Best-effort logical delete: overwrite stored values with empty strings
            configRepo.addConfiguration(new Configuration(prefix + ".iv", ""));
            configRepo.addConfiguration(new Configuration(prefix + ".ct", ""));
        } catch (Exception ignored) {}
    }

}

