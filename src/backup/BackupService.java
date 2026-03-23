// PART 11 — backup/BackupService.java
package backup;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class BackupService {

    private static final String VAULT = "vault.dat";
    private static final String BACKUP_DIR = "backup";
    private static final String META_FILE = "backup/backup_index.tsv";

    public static class BackupEntry {
        private final String fileName;
        private final String createdAtIso;
        private final long sizeBytes;
        private final String sha256;

        public BackupEntry(String fileName, String createdAtIso, long sizeBytes, String sha256) {
            this.fileName = fileName;
            this.createdAtIso = createdAtIso;
            this.sizeBytes = sizeBytes;
            this.sha256 = sha256;
        }

        public String getFileName() {
            return fileName;
        }

        public String getCreatedAtIso() {
            return createdAtIso;
        }

        public long getSizeBytes() {
            return sizeBytes;
        }

        public String getSha256() {
            return sha256;
        }

        @Override
        public String toString() {
            return createdAtIso + " | " + fileName + " | " + sizeBytes + " bytes";
        }
    }

    public static BackupEntry exportBackup() throws Exception {

        ensureBackupDir();
        File vault = new File(VAULT);
        if (!vault.exists()) {
            throw new FileNotFoundException("No vault file exists yet.");
        }

        String timestamp =
                LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyy_MM_dd_HH_mm_ss"));

        File backup =
                new File(BACKUP_DIR + "/vault_backup_" + timestamp + ".enc");

        try (FileInputStream in = new FileInputStream(vault);
             FileOutputStream out = new FileOutputStream(backup)) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }

        String createdAtIso = Instant.now().toString();
        long size = backup.length();
        String hash = sha256(backup);
        BackupEntry entry = new BackupEntry(backup.getName(), createdAtIso, size, hash);
        appendMetadata(entry);
        return entry;
    }

    public static List<BackupEntry> listBackups() throws Exception {
        ensureBackupDir();
        List<BackupEntry> entries = new ArrayList<>();
        File meta = new File(META_FILE);
        if (meta.exists()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(meta), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) {
                        continue;
                    }
                    String[] parts = line.split("\t", 4);
                    if (parts.length != 4) {
                        continue;
                    }
                    long size;
                    try {
                        size = Long.parseLong(parts[2]);
                    } catch (NumberFormatException ex) {
                        continue;
                    }
                    entries.add(new BackupEntry(parts[0], parts[1], size, parts[3]));
                }
            }
        }
        if (entries.isEmpty()) {
            File[] files = new File(BACKUP_DIR).listFiles((dir, name) -> name.startsWith("vault_backup_") && name.endsWith(".enc"));
            if (files != null) {
                for (File file : files) {
                    entries.add(new BackupEntry(
                            file.getName(),
                            Instant.ofEpochMilli(file.lastModified()).toString(),
                            file.length(),
                            sha256(file)
                    ));
                }
            }
        }
        entries.sort(Comparator.comparing(BackupEntry::getCreatedAtIso).reversed());
        return entries;
    }

    public static void restoreBackup(BackupEntry entry) throws Exception {
        File source = new File(BACKUP_DIR, entry.getFileName());
        if (!source.exists()) {
            throw new FileNotFoundException("Backup file not found: " + source.getName());
        }
        Files.copy(source.toPath(), new File(VAULT).toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    public static BackupEntry restoreLatest() throws Exception {
        List<BackupEntry> backups = listBackups();
        if (backups.isEmpty()) {
            throw new FileNotFoundException("No backups available.");
        }
        BackupEntry latest = backups.get(0);
        restoreBackup(latest);
        return latest;
    }

    private static void ensureBackupDir() {
        File dir = new File(BACKUP_DIR);
        if (!dir.exists()) {
            dir.mkdir();
        }
    }

    private static void appendMetadata(BackupEntry entry) throws Exception {
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(META_FILE, true), StandardCharsets.UTF_8))) {
            writer.write(entry.getFileName());
            writer.write('\t');
            writer.write(entry.getCreatedAtIso());
            writer.write('\t');
            writer.write(Long.toString(entry.getSizeBytes()));
            writer.write('\t');
            writer.write(entry.getSha256());
            writer.newLine();
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        byte[] hash = digest.digest();
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
