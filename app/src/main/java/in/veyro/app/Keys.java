package in.veyro.app;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Your AI key and the PC pairing, encrypted with a key that can't leave this phone's secure storage. */
final class Keys {
    private static final String ALIAS = "veyro";
    private final SharedPreferences prefs;
    private final Map<String, String> open = new HashMap<>();
    Keys(SharedPreferences p) { prefs = p; }

    private static SecretKey key() throws GeneralSecurityException, java.io.IOException {
        KeyStore s = KeyStore.getInstance("AndroidKeyStore");
        s.load(null);
        if (s.containsAlias(ALIAS)) return (SecretKey) s.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    synchronized String get(String name) {
        if (open.containsKey(name)) return open.get(name);
        String v = "", kept = prefs.getString("secret_" + name, null);
        if (kept != null) try {
            byte[] b = Base64.decode(kept, Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, b, 0, 12));
            v = new String(c.doFinal(b, 12, b.length - 12), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | java.io.IOException | RuntimeException e) { v = ""; }          // unreadable: ask for it again
        open.put(name, v);
        return v;
    }
    synchronized void put(String name, String value) {
        if (value == null || value.isEmpty()) { open.put(name, ""); prefs.edit().remove("secret_" + name).apply(); return; }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV(), x = c.doFinal(value.getBytes(StandardCharsets.UTF_8)), all = Arrays.copyOf(iv, iv.length + x.length);
            System.arraycopy(x, 0, all, iv.length, x.length);
            prefs.edit().putString("secret_" + name, Base64.encodeToString(all, Base64.NO_WRAP)).apply();
            open.put(name, value);
        } catch (GeneralSecurityException | java.io.IOException e) { throw new in.veyro.core.Refused("This phone's secure storage isn't working, so I didn't save that."); }
    }
}
