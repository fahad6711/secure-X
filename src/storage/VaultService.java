package storage;

import javax.crypto.SecretKey;
import java.util.List;

public class VaultService {

    private final SecretKey vaultEncryptionKey;

    public VaultService(SecretKey vaultEncryptionKey) {
        this.vaultEncryptionKey = vaultEncryptionKey;
    }

    public List<Credential> loadCredentials() throws Exception {
        return VaultStorageService.load(vaultEncryptionKey);
    }

    public void saveCredentials(List<Credential> credentials) throws Exception {
        VaultStorageService.save(credentials, vaultEncryptionKey);
    }
}
