package auth;

import crypto.CryptoService;
import security.KeyManager;
import storage.Credential;
import storage.VaultStorageService;

import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.spec.KeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Properties;

public class AuthService {

    private static final String AUTH_FILE = "auth.dat";
    private static final int ITERATIONS = 65536;
    private static final int KEY_LENGTH = 256;
    private static final int MAX_PASSWORD_ATTEMPTS = 3;
    private static final int MAX_RECOVERY_ATTEMPTS = 5;
    private static final long LOCKOUT_MS = 5 * 60 * 1000L;

    private String pendingMigrationRecoveryKey;

    private enum AuthFormat {
        LEGACY_COLON,
        HASH_ONLY_V1,
        VEK_V2
    }

    private static class AuthRecord {
        AuthFormat format;

        byte[] passSalt;
        byte[] passHash;

        byte[] recoverySalt;
        byte[] recoveryHash;

        byte[] encryptedVekMaster;
        byte[] encryptedVekRecovery;
        byte[] ivMaster;
        byte[] ivRecovery;

        int failedPasswordAttempts;
        int failedRecoveryAttempts;
        long lockUntilEpochMs;
    }

    public boolean authExists() {
        return new File(AUTH_FILE).exists();
    }

    public String createAuth(String password) throws Exception {
        String normalizedPassword = normalizeRequired(password, "Master password");

        SecretKey vek = KeyManager.generateVek();
        String recoveryKey = KeyManager.generateRecoveryKey();

        byte[] passSalt = CryptoService.generateSalt();
        byte[] recoverySalt = CryptoService.generateSalt();

        byte[] passHash = hash(normalizedPassword, passSalt);
        byte[] recoveryHash = hash(recoveryKey, recoverySalt);

        SecretKey masterAccessKey = KeyManager.deriveAccessKey(normalizedPassword, passSalt);
        SecretKey recoveryAccessKey = KeyManager.deriveAccessKey(recoveryKey, recoverySalt);

        CryptoService.EncryptionEnvelope masterEnvelope = KeyManager.encryptVek(vek, masterAccessKey);
        CryptoService.EncryptionEnvelope recoveryEnvelope = KeyManager.encryptVek(vek, recoveryAccessKey);

        AuthRecord record = new AuthRecord();
        record.format = AuthFormat.VEK_V2;
        record.passSalt = passSalt;
        record.passHash = passHash;
        record.recoverySalt = recoverySalt;
        record.recoveryHash = recoveryHash;
        record.encryptedVekMaster = masterEnvelope.getCiphertext();
        record.ivMaster = masterEnvelope.getIv();
        record.encryptedVekRecovery = recoveryEnvelope.getCiphertext();
        record.ivRecovery = recoveryEnvelope.getIv();
        record.failedPasswordAttempts = 0;
        record.failedRecoveryAttempts = 0;
        record.lockUntilEpochMs = 0L;

        saveRecord(record);
        pendingMigrationRecoveryKey = null;
        return recoveryKey;
    }

    public void createAuth(String password, String question, String answer) throws Exception {
        createAuth(password);
    }

    public boolean verifyPassword(String password) throws Exception {
        AuthRecord record = loadRecord();

        long now = System.currentTimeMillis();
        if (record.lockUntilEpochMs > now) {
            long seconds = (record.lockUntilEpochMs - now + 999) / 1000;
            throw new IllegalStateException("Too many failed attempts. Try again in " + seconds + " seconds.");
        }

        byte[] testHash = hash(password, record.passSalt);
        boolean match = Arrays.equals(record.passHash, testHash);

        if (match) {
            record.failedPasswordAttempts = 0;
            record.lockUntilEpochMs = 0L;
            saveRecord(record);
            return true;
        }

        record.failedPasswordAttempts++;
        if (record.failedPasswordAttempts >= MAX_PASSWORD_ATTEMPTS) {
            record.lockUntilEpochMs = now + LOCKOUT_MS;
            record.failedPasswordAttempts = 0;
        }
        saveRecord(record);
        return false;
    }

    public boolean hasRecoveryKeyConfigured() throws Exception {
        AuthRecord record = loadRecord();
        return record.recoverySalt != null && record.recoveryHash != null;
    }

    public boolean verifyRecoveryKey(String recoveryKey) throws Exception {
        AuthRecord record = loadRecord();
        long now = System.currentTimeMillis();
        if (record.lockUntilEpochMs > now) {
            return false;
        }
        if (record.recoverySalt == null || record.recoveryHash == null) {
            return false;
        }

        String normalizedRecoveryKey = normalizeRequired(recoveryKey, "Recovery key");
        byte[] test = hash(normalizedRecoveryKey, record.recoverySalt);
        boolean match = Arrays.equals(record.recoveryHash, test);

        if (match) {
            record.failedRecoveryAttempts = 0;
            saveRecord(record);
            return true;
        }

        record.failedRecoveryAttempts++;
        if (record.failedRecoveryAttempts >= MAX_RECOVERY_ATTEMPTS) {
            record.lockUntilEpochMs = now + LOCKOUT_MS;
            record.failedRecoveryAttempts = 0;
        }
        saveRecord(record);
        return false;
    }

    public SecretKey deriveVaultKey(String password) throws Exception {
        String normalizedPassword = normalizeRequired(password, "Master password");
        AuthRecord record = loadRecord();

        if (record.format == AuthFormat.VEK_V2) {
            SecretKey masterAccessKey = KeyManager.deriveAccessKey(normalizedPassword, record.passSalt);
            return KeyManager.decryptVek(record.ivMaster, record.encryptedVekMaster, masterAccessKey);
        }

        return migrateLegacyToVek(record, normalizedPassword);
    }

    public void resetMasterPasswordWithRecoveryKey(String recoveryKey, String newPassword) throws Exception {
        String normalizedNewPassword = normalizeRequired(newPassword, "New master password");

        AuthRecord record = loadRecord();
        if (record.format != AuthFormat.VEK_V2) {
            throw new IllegalStateException("Please log in once with your master password to complete secure migration first.");
        }

        if (!verifyRecoveryKey(recoveryKey)) {
            throw new IllegalArgumentException("Recovery verification failed.");
        }

        AuthRecord current = loadRecord();
        AuthRecord previous = copyRecord(current);
        String normalizedRecoveryKey = normalizeRequired(recoveryKey, "Recovery key");

        SecretKey recoveryAccessKey = KeyManager.deriveAccessKey(normalizedRecoveryKey, current.recoverySalt);
        SecretKey vek = KeyManager.decryptVek(current.ivRecovery, current.encryptedVekRecovery, recoveryAccessKey);

        byte[] newPassSalt = CryptoService.generateSalt();
        byte[] newPassHash = hash(normalizedNewPassword, newPassSalt);
        SecretKey newMasterAccessKey = KeyManager.deriveAccessKey(normalizedNewPassword, newPassSalt);
        CryptoService.EncryptionEnvelope newMasterEnvelope = KeyManager.encryptVek(vek, newMasterAccessKey);

        current.passSalt = newPassSalt;
        current.passHash = newPassHash;
        current.encryptedVekMaster = newMasterEnvelope.getCiphertext();
        current.ivMaster = newMasterEnvelope.getIv();
        current.failedPasswordAttempts = 0;
        current.failedRecoveryAttempts = 0;
        current.lockUntilEpochMs = 0L;

        try {
            saveRecord(current);
            pendingMigrationRecoveryKey = null;
        } catch (Exception ex) {
            saveRecord(previous);
            throw ex;
        }
    }

    public String consumeMigrationRecoveryKey() {
        String key = pendingMigrationRecoveryKey;
        pendingMigrationRecoveryKey = null;
        return key;
    }

    private SecretKey migrateLegacyToVek(AuthRecord record, String password) throws Exception {
        if (!Arrays.equals(hash(password, record.passSalt), record.passHash)) {
            throw new SecurityException("Master password is invalid.");
        }

        SecretKey oldVaultKey = CryptoService.deriveKey(password, record.passSalt);
        ArrayList<Credential> credentials = new ArrayList<>(VaultStorageService.load(oldVaultKey));

        SecretKey newVek = KeyManager.generateVek();
        String newRecoveryKey = KeyManager.generateRecoveryKey();

        byte[] recoverySalt = CryptoService.generateSalt();
        byte[] recoveryHash = hash(newRecoveryKey, recoverySalt);

        SecretKey masterAccessKey = KeyManager.deriveAccessKey(password, record.passSalt);
        SecretKey recoveryAccessKey = KeyManager.deriveAccessKey(newRecoveryKey, recoverySalt);

        CryptoService.EncryptionEnvelope masterEnvelope = KeyManager.encryptVek(newVek, masterAccessKey);
        CryptoService.EncryptionEnvelope recoveryEnvelope = KeyManager.encryptVek(newVek, recoveryAccessKey);

        AuthRecord upgraded = copyRecord(record);
        upgraded.format = AuthFormat.VEK_V2;
        upgraded.recoverySalt = recoverySalt;
        upgraded.recoveryHash = recoveryHash;
        upgraded.encryptedVekMaster = masterEnvelope.getCiphertext();
        upgraded.ivMaster = masterEnvelope.getIv();
        upgraded.encryptedVekRecovery = recoveryEnvelope.getCiphertext();
        upgraded.ivRecovery = recoveryEnvelope.getIv();
        upgraded.failedPasswordAttempts = 0;
        upgraded.failedRecoveryAttempts = 0;
        upgraded.lockUntilEpochMs = 0L;

        boolean hadVault = VaultStorageService.hasVaultData();
        Path backupPath = VaultStorageService.backupExistingVaultForReset();

        try {
            VaultStorageService.save(credentials, newVek);
            saveRecord(upgraded);
            pendingMigrationRecoveryKey = newRecoveryKey;
            return newVek;
        } catch (Exception ex) {
            rollbackVaultAfterMigrationFailure(hadVault, backupPath);
            throw new IOException("Secure migration failed. Existing data was restored.", ex);
        }
    }

    private void rollbackVaultAfterMigrationFailure(boolean hadVault, Path backupPath) {
        try {
            if (hadVault && backupPath != null) {
                Files.copy(backupPath, Path.of(VaultStorageService.VAULT_FILE), StandardCopyOption.REPLACE_EXISTING);
            } else if (!hadVault) {
                VaultStorageService.deleteVaultFileIfPresent();
            }
        } catch (Exception ignored) {
            // Keep original exception as primary; caller already gets migration failure.
        }
    }

    private byte[] hash(String input, byte[] salt) throws Exception {
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        KeySpec spec = new PBEKeySpec(input.toCharArray(), salt, ITERATIONS, KEY_LENGTH);
        return factory.generateSecret(spec).getEncoded();
    }

    private AuthRecord loadRecord() throws Exception {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(AUTH_FILE), StandardCharsets.UTF_8))) {
            reader.mark(16384);
            String firstLine = reader.readLine();
            if (firstLine == null || firstLine.isBlank()) {
                throw new IOException("auth.dat is empty or invalid.");
            }

            AuthRecord legacy = tryParseLegacyRecord(firstLine);
            if (legacy != null) {
                return legacy;
            }

            reader.reset();
            Properties p = new Properties();
            p.load(reader);

            if ("2".equals(p.getProperty("authVersion"))) {
                return parseV2(p);
            }
            return parseV1(p);
        } catch (IllegalArgumentException ex) {
            throw new IOException("auth.dat is malformed.", ex);
        }
    }

    private AuthRecord parseV1(Properties p) {
        AuthRecord record = new AuthRecord();
        record.format = AuthFormat.HASH_ONLY_V1;
        record.passSalt = Base64.getDecoder().decode(required(p, "passSalt"));
        record.passHash = Base64.getDecoder().decode(required(p, "passHash"));

        String recoverySaltValue = p.getProperty("recoverySalt");
        String recoveryHashValue = p.getProperty("recoveryHash");
        record.recoverySalt = (recoverySaltValue == null || recoverySaltValue.isBlank())
                ? null
                : Base64.getDecoder().decode(recoverySaltValue);
        record.recoveryHash = (recoveryHashValue == null || recoveryHashValue.isBlank())
                ? null
                : Base64.getDecoder().decode(recoveryHashValue);

        record.encryptedVekMaster = null;
        record.encryptedVekRecovery = null;
        record.ivMaster = null;
        record.ivRecovery = null;

        record.failedPasswordAttempts = Integer.parseInt(p.getProperty("failedPasswordAttempts", "0"));
        record.failedRecoveryAttempts = Integer.parseInt(p.getProperty("failedRecoveryAttempts", "0"));
        record.lockUntilEpochMs = Long.parseLong(p.getProperty("lockUntilEpochMs", "0"));
        return record;
    }

    private AuthRecord parseV2(Properties p) {
        AuthRecord record = new AuthRecord();
        record.format = AuthFormat.VEK_V2;
        record.passSalt = Base64.getDecoder().decode(required(p, "saltMaster"));
        record.passHash = Base64.getDecoder().decode(required(p, "masterPasswordHash"));
        record.recoverySalt = Base64.getDecoder().decode(required(p, "saltRecovery"));
        record.recoveryHash = Base64.getDecoder().decode(required(p, "recoveryKeyHash"));

        record.encryptedVekMaster = Base64.getDecoder().decode(required(p, "encryptedVekMaster"));
        record.encryptedVekRecovery = Base64.getDecoder().decode(required(p, "encryptedVekRecovery"));
        record.ivMaster = Base64.getDecoder().decode(required(p, "ivMaster"));
        record.ivRecovery = Base64.getDecoder().decode(required(p, "ivRecovery"));

        record.failedPasswordAttempts = Integer.parseInt(p.getProperty("failedPasswordAttempts", "0"));
        record.failedRecoveryAttempts = Integer.parseInt(p.getProperty("failedRecoveryAttempts", "0"));
        record.lockUntilEpochMs = Long.parseLong(p.getProperty("lockUntilEpochMs", "0"));
        return record;
    }

    private AuthRecord tryParseLegacyRecord(String line) {
        String[] parts = line.split(":", 5);
        if (parts.length != 5) {
            return null;
        }
        try {
            AuthRecord record = new AuthRecord();
            record.format = AuthFormat.LEGACY_COLON;
            record.passSalt = Base64.getDecoder().decode(parts[0]);
            record.passHash = Base64.getDecoder().decode(parts[1]);
            record.recoverySalt = null;
            record.recoveryHash = null;
            record.encryptedVekMaster = null;
            record.encryptedVekRecovery = null;
            record.ivMaster = null;
            record.ivRecovery = null;
            record.failedPasswordAttempts = 0;
            record.failedRecoveryAttempts = 0;
            record.lockUntilEpochMs = 0L;
            return record;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private void saveRecord(AuthRecord record) throws Exception {
        Properties p = new Properties();

        if (record.format == AuthFormat.VEK_V2) {
            p.setProperty("authVersion", "2");
            p.setProperty("masterPasswordHash", Base64.getEncoder().encodeToString(record.passHash));
            p.setProperty("recoveryKeyHash", Base64.getEncoder().encodeToString(record.recoveryHash));
            p.setProperty("saltMaster", Base64.getEncoder().encodeToString(record.passSalt));
            p.setProperty("saltRecovery", Base64.getEncoder().encodeToString(record.recoverySalt));
            p.setProperty("encryptedVekMaster", Base64.getEncoder().encodeToString(record.encryptedVekMaster));
            p.setProperty("encryptedVekRecovery", Base64.getEncoder().encodeToString(record.encryptedVekRecovery));
            p.setProperty("ivMaster", Base64.getEncoder().encodeToString(record.ivMaster));
            p.setProperty("ivRecovery", Base64.getEncoder().encodeToString(record.ivRecovery));
        } else {
            p.setProperty("passSalt", Base64.getEncoder().encodeToString(record.passSalt));
            p.setProperty("passHash", Base64.getEncoder().encodeToString(record.passHash));
            if (record.recoverySalt != null && record.recoveryHash != null) {
                p.setProperty("recoverySalt", Base64.getEncoder().encodeToString(record.recoverySalt));
                p.setProperty("recoveryHash", Base64.getEncoder().encodeToString(record.recoveryHash));
            }
        }

        p.setProperty("failedPasswordAttempts", Integer.toString(record.failedPasswordAttempts));
        p.setProperty("failedRecoveryAttempts", Integer.toString(record.failedRecoveryAttempts));
        p.setProperty("lockUntilEpochMs", Long.toString(record.lockUntilEpochMs));

        Path target = Path.of(AUTH_FILE);
        Path parent = target.toAbsolutePath().getParent();
        if (parent == null) {
            parent = Path.of(".").toAbsolutePath();
        }

        Path temp = Files.createTempFile(parent, "auth_", ".tmp");
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(temp), StandardCharsets.UTF_8))) {
            p.store(writer, "SecureX auth data");
            writer.flush();
            replaceAtomically(temp, target);
        } catch (Exception ex) {
            Files.deleteIfExists(temp);
            throw ex;
        }
    }

    private String required(Properties p, String key) {
        String value = p.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing auth field: " + key);
        }
        return value;
    }

    private String normalizeRequired(String input, String fieldName) {
        if (input == null || input.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be empty.");
        }
        return input.trim();
    }

    private AuthRecord copyRecord(AuthRecord source) {
        AuthRecord c = new AuthRecord();
        c.format = source.format;
        c.passSalt = source.passSalt == null ? null : source.passSalt.clone();
        c.passHash = source.passHash == null ? null : source.passHash.clone();
        c.recoverySalt = source.recoverySalt == null ? null : source.recoverySalt.clone();
        c.recoveryHash = source.recoveryHash == null ? null : source.recoveryHash.clone();
        c.encryptedVekMaster = source.encryptedVekMaster == null ? null : source.encryptedVekMaster.clone();
        c.encryptedVekRecovery = source.encryptedVekRecovery == null ? null : source.encryptedVekRecovery.clone();
        c.ivMaster = source.ivMaster == null ? null : source.ivMaster.clone();
        c.ivRecovery = source.ivRecovery == null ? null : source.ivRecovery.clone();
        c.failedPasswordAttempts = source.failedPasswordAttempts;
        c.failedRecoveryAttempts = source.failedRecoveryAttempts;
        c.lockUntilEpochMs = source.lockUntilEpochMs;
        return c;
    }

    private void replaceAtomically(Path source, Path target) throws Exception {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
