package crypto;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;

public class CryptoService {

    private static final int ITERATIONS = 65536;
    private static final int KEY_LENGTH = 256;
    private static final int GCM_IV_BYTES = 12;

    public static class EncryptionEnvelope {
        private final byte[] iv;
        private final byte[] ciphertext;

        public EncryptionEnvelope(byte[] iv, byte[] ciphertext) {
            this.iv = iv;
            this.ciphertext = ciphertext;
        }

        public byte[] getIv() {
            return iv;
        }

        public byte[] getCiphertext() {
            return ciphertext;
        }
    }

    public static byte[] generateSalt() {

        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);

        return salt;
    }

    public static SecretKey deriveKey(String password, byte[] salt) throws Exception {

        SecretKeyFactory factory =
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");

        KeySpec spec =
                new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH);

        byte[] key = factory.generateSecret(spec).getEncoded();

        return new SecretKeySpec(key, "AES");
    }

    public static String encrypt(String data, SecretKey key) throws Exception {

        EncryptionEnvelope envelope = encryptBytes(data.getBytes(StandardCharsets.UTF_8), key);
        byte[] combined = combineIvAndCiphertext(envelope.getIv(), envelope.getCiphertext());
        return Base64.getEncoder().encodeToString(combined);
    }

    public static String decrypt(String encryptedData, SecretKey key) throws Exception {

        byte[] decoded = Base64.getDecoder().decode(encryptedData);
        EncryptionEnvelope envelope = splitIvAndCiphertext(decoded);
        byte[] decrypted = decryptBytes(envelope.getIv(), envelope.getCiphertext(), key);
        return new String(decrypted, StandardCharsets.UTF_8);
    }

    public static EncryptionEnvelope encryptBytes(byte[] data, SecretKey key) throws Exception {
        byte[] iv = new byte[GCM_IV_BYTES];
        new SecureRandom().nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        byte[] encrypted = cipher.doFinal(data);
        return new EncryptionEnvelope(iv, encrypted);
    }

    public static byte[] decryptBytes(byte[] iv, byte[] ciphertext, SecretKey key) throws Exception {
        if (iv == null || iv.length != GCM_IV_BYTES) {
            throw new IllegalArgumentException("Invalid IV.");
        }
        if (ciphertext == null || ciphertext.length == 0) {
            throw new IllegalArgumentException("Invalid ciphertext.");
        }

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        return cipher.doFinal(ciphertext);
    }

    public static byte[] combineIvAndCiphertext(byte[] iv, byte[] ciphertext) {
        byte[] combined = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
        return combined;
    }

    public static EncryptionEnvelope splitIvAndCiphertext(byte[] combined) {
        if (combined == null || combined.length <= GCM_IV_BYTES) {
            throw new IllegalArgumentException("Encrypted payload is invalid.");
        }

        byte[] iv = new byte[GCM_IV_BYTES];
        byte[] ciphertext = new byte[combined.length - GCM_IV_BYTES];
        System.arraycopy(combined, 0, iv, 0, GCM_IV_BYTES);
        System.arraycopy(combined, GCM_IV_BYTES, ciphertext, 0, ciphertext.length);

        return new EncryptionEnvelope(iv, ciphertext);
    }
}
