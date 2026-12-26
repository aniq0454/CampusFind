package my.edu.uitm.campusfind;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class SessionStore {
    private static final String ALIAS = "campusfind-session";
    private final SharedPreferences prefs;

    SessionStore(Context context) { prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE); }

    Firebase.Session load() {
        if (!prefs.contains("uid")) return null;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(prefs.getString("iv", ""), Base64.NO_WRAP)));
            String clear = new String(cipher.doFinal(Base64.decode(prefs.getString("refresh", ""), Base64.NO_WRAP)), StandardCharsets.UTF_8);
            String[] values = clear.split("\n", 2);
            return new Firebase.Session(prefs.getString("uid", ""), values[0], values[1]);
        } catch (Exception ignored) { clear(); return null; }
    }

    void save(Firebase.Session session) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] encrypted = cipher.doFinal((session.email + "\n" + session.refresh).getBytes(StandardCharsets.UTF_8));
            prefs.edit().putString("uid", session.uid).putString("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                    .putString("refresh", Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply();
        } catch (Exception ignored) { clear(); }
    }

    void clear() { prefs.edit().clear().apply(); }

    private static SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
}
