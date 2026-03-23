package security;

import crypto.CryptoService;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

public class KeyManager {

    private static final int VEK_BYTES = 32;
    private static final int RECOVERY_KEY_BYTES = 32;

    public static SecretKey generateVek() {
        byte[] raw = new byte[VEK_BYTES];
        new SecureRandom().nextBytes(raw);
        return new SecretKeySpec(raw, "AES");
    }

    public static String generateRecoveryKey() {
        byte[] raw = new byte[RECOVERY_KEY_BYTES];
        new SecureRandom().nextBytes(raw);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    public static SecretKey deriveAccessKey(String secret, byte[] salt) throws Exception {
        return CryptoService.deriveKey(secret, salt);
    }

    public static CryptoService.EncryptionEnvelope encryptVek(SecretKey vek, SecretKey wrappingKey) throws Exception {
        return CryptoService.encryptBytes(vek.getEncoded(), wrappingKey);
    }

    public static SecretKey decryptVek(byte[] iv, byte[] encryptedVek, SecretKey wrappingKey) throws Exception {
        byte[] raw = CryptoService.decryptBytes(iv, encryptedVek, wrappingKey);
        if (raw.length != VEK_BYTES) {
            throw new IllegalArgumentException("Decrypted VEK is invalid.");
        }
        return new SecretKeySpec(raw, "AES");
    }
}
