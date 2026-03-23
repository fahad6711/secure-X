// PART 9 — storage/VaultStorageService.java
package storage;

import crypto.CryptoService;

import javax.crypto.SecretKey;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;

public class VaultStorageService {

    public static final String VAULT_FILE = "vault.dat";
    private static final Charset UTF8 = StandardCharsets.UTF_8;

    public static void save(List<Credential> credentials, SecretKey key) throws Exception {

        try (ByteArrayOutputStream byteStream = new ByteArrayOutputStream();
             ObjectOutputStream out = new ObjectOutputStream(byteStream)) {
            out.writeObject(credentials);

            String encoded = Base64.getEncoder()
                    .encodeToString(byteStream.toByteArray());

            String encrypted = CryptoService.encrypt(encoded, key);
            writeAtomically(Path.of(VAULT_FILE), encrypted);
        }
    }

    public static List<Credential> load(SecretKey key) throws Exception {

        File file = new File(VAULT_FILE);

        if (!file.exists()) {
            return new ArrayList<>();
        }

        String encrypted;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), UTF8))) {
            encrypted = reader.readLine();
        }
        if (encrypted == null || encrypted.isBlank()) {
            throw new IOException("vault.dat is empty or invalid.");
        }

        String decrypted = CryptoService.decrypt(encrypted, key);

        byte[] decoded = Base64.getDecoder().decode(decrypted);

        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(decoded))) {
            return (List<Credential>) in.readObject();
        }
    }

    public static boolean hasVaultData() {
        File file = new File(VAULT_FILE);
        return file.exists() && file.length() > 0;
    }

    public static Path backupExistingVaultForReset() throws Exception {
        Path source = Path.of(VAULT_FILE);
        if (!Files.exists(source)) {
            return null;
        }
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        Path backup = Path.of("vault_reset_backup_" + stamp + ".dat");
        Files.copy(source, backup, StandardCopyOption.REPLACE_EXISTING);
        return backup;
    }

    public static void deleteVaultFileIfPresent() throws Exception {
        Files.deleteIfExists(Path.of(VAULT_FILE));
    }

    private static void writeAtomically(Path target, String data) throws Exception {
        Path parent = target.toAbsolutePath().getParent();
        if (parent == null) {
            parent = Path.of(".").toAbsolutePath();
        }
        Path temp = Files.createTempFile(parent, "vault_", ".tmp");
        try {
            Files.writeString(temp, data, UTF8);
            replaceAtomically(temp, target);
        } catch (Exception ex) {
            Files.deleteIfExists(temp);
            throw ex;
        }
    }

    private static void replaceAtomically(Path source, Path target) throws Exception {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
