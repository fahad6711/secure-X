// PART 10 — service/VaultManager.java
package service;

import storage.Credential;
import storage.VaultService;

import javax.crypto.SecretKey;
import java.util.ArrayList;
import java.util.List;

public class VaultManager {

    private List<Credential> credentials;
    private final VaultService vaultService;

    public VaultManager(SecretKey key) throws Exception {

        this.vaultService = new VaultService(key);
        this.credentials = vaultService.loadCredentials();
    }

    public List<Credential> getAll() {
        return credentials;
    }

    public void add(String service, String user, String pass) throws Exception {

        credentials.add(new Credential(service, user, pass));

        save();
    }

    public void delete(Credential credential) throws Exception {

        credentials.remove(credential);

        save();
    }

    public List<Credential> search(String query) {

        List<Credential> result = new ArrayList<>();

        for (Credential c : credentials) {

            if (c.getService().toLowerCase().contains(query.toLowerCase()) ||
                c.getUsername().toLowerCase().contains(query.toLowerCase())) {

                result.add(c);
            }
        }

        return result;
    }

    public void save() throws Exception {

        vaultService.saveCredentials(credentials);
    }

    public void reload() throws Exception {
        this.credentials = vaultService.loadCredentials();
    }
}
