# Developer Notes

## Facts vs assumptions
- Facts in this document are derived from current source files under `src/`.
- Assumptions are explicitly labeled.

## 1) Project understanding

### Application type (fact)
- JavaFX desktop UI app.
- Main entrypoint: `app.Main` (`src/app/Main.java`).

### Purpose (fact)
- Local password manager storing credentials encrypted at rest.
- Master password gates decryption key derivation.

### Main entry points (fact)
- `app.Main.start(Stage)` chooses initial scene (setup or login).
- `ui.SetupView` handles first-time auth initialization.
- `ui.LoginView` authenticates and opens dashboard.
- `ui.DashboardView` performs credential operations.

### Key modules and responsibilities (fact)
- `auth.AuthService`: auth file lifecycle, PBKDF2 hashing, verification, vault key derivation.
- `crypto.CryptoService`: salt generation, key derivation, AES-GCM encrypt/decrypt.
- `service.VaultManager`: in-memory credential list operations + persistence triggers.
- `storage.VaultStorageService`: encrypted persistence of serialized credential list.
- `storage.Credential`: serializable credential model.
- `ui.*`: JavaFX presentation and event handlers.
- `backup.BackupService`: timestamped backup export of `vault.dat`.
- `security.PasswordGenerator`: random password generation.

## 2) Architecture analysis

### Pattern (fact)
- Layered/monolithic desktop architecture, with partial MVC separation.
- UI directly calls service/auth/storage-adjacent APIs.

### Component interaction (fact)
1. `Main` checks `AuthService.authExists()`.
2. Setup flow writes `auth.dat`.
3. Login flow verifies password and derives AES key.
4. `VaultManager` loads decrypted credential list via `VaultStorageService`.
5. Dashboard manipulates in-memory list, then persists encrypted vault.

### Data flow (fact)
- Input: user fields in JavaFX controls.
- Processing: validation (minimal), auth hash compare, PBKDF2 key derivation, list mutation, AES-GCM encrypt/decrypt.
- Output: JavaFX UI updates, `auth.dat`, `vault.dat`, backup files, system clipboard.

### Dependencies (fact)
- JavaFX controls (`module-info.java` requires `javafx.controls`).
- Java crypto APIs (`javax.crypto`, `java.security`).
- Java AWT clipboard (`java.desktop`) used from JavaFX dashboard.
- Java serialization (`ObjectInputStream` / `ObjectOutputStream`).

## 3) Code inspection

### Important classes and critical logic (fact)
- `Main`: startup routing and scene creation.
- `AuthService`: critical auth decisions and key material derivation.
- `CryptoService`: confidentiality + integrity boundary for vault bytes.
- `VaultStorageService`: persistence boundary and object serialization.
- `VaultManager`: mutation orchestration (`add/delete/search/save`).
- `DashboardView`: primary user workflow and events.

### Bad practices / design issues (fact)
- Tight coupling: UI classes instantiate concrete services directly (`new AuthService()`, `new VaultManager()`), limiting testability.
- Missing abstraction: no interfaces for auth/storage/service layers.
- Error handling: many `catch` blocks only print stack trace; no user feedback.
- Packaging fragility: stylesheet loaded by disk path (`file:src/resources/theme.css`).
- Serialization fragility: `Credential` has no `serialVersionUID`.
- Inconsistent resource management: several streams/readers not in try-with-resources.
- AWT in JavaFX UI thread path for clipboard.

## 4) Debugging insight (possible bugs and instability)

### High-risk findings (fact + reasoning)
1. Fragile CSS loading
- Location: `src/app/Main.java:25`
- Why: `file:src/resources/theme.css` depends on running from project root and fails in packaged JAR/deployment.

2. Abrupt process termination on auth attempts
- Location: `src/auth/AuthService.java:59-64`
- Why: `System.exit(0)` inside domain service kills app immediately, bypassing controlled UI error flow.

3. Silent login failure UX
- Location: `src/ui/LoginView.java:69-85`
- Why: wrong password path does nothing visible unless exception; user receives no feedback.

4. Backup fails if vault missing
- Location: `src/backup/BackupService.java:28`
- Why: direct `new FileInputStream("vault.dat")` throws when no credential has been saved.

5. Serialization compatibility risk
- Location: `src/storage/Credential.java`
- Why: no explicit `serialVersionUID`; future class changes may break deserialization.

6. Resource leaks risk on exceptional paths
- Location: `src/storage/VaultStorageService.java:18-30`, `50-53`
- Why: streams are manually closed or not closed at all for `ObjectInputStream`/`ObjectOutputStream`.

### UI/threading-specific risks
- JavaFX + AWT clipboard mix
  - Location: `src/ui/DashboardView.java:13-14`, `119-121`
  - Why: toolkit mixing can create platform-specific issues; JavaFX `Clipboard` API is safer.
- Blocking I/O on UI thread
  - Locations: button handlers in `LoginView`, `DashboardView`, `AddCredentialDialog`
  - Why: file and crypto operations execute on JavaFX thread and can freeze UI for larger data.

## 5) Runtime behavior walkthrough

### First launch (fact)
1. `Main.start()` runs.
2. `AuthService.authExists()` false -> loads `SetupView`.
3. User enters master/question/answer, clicks Create.
4. `AuthService.createAuth()` writes `auth.dat`.
5. UI switches to `LoginView`.

### Normal login (fact)
1. User enters password, clicks Login.
2. `AuthService.verifyPassword()` compares PBKDF2 hash.
3. If valid, `deriveVaultKey()` from password + stored salt.
4. `VaultManager` loads `vault.dat` (or empty list).
5. UI root replaced with `DashboardView`.

### Dashboard interactions (fact)
- Search field listener filters by service/username (`VaultManager.search`).
- Add opens modal dialog; on Add, `VaultManager.add()` mutates list + saves encrypted vault.
- Delete removes selected credential + saves.
- Copy places plaintext password into system clipboard.
- Backup copies encrypted vault file to timestamped `backup/*.enc`.

## 6) Specific improvements and corrected snippets

### A) Load CSS from classpath (recommended)
```java
// Main.java
String css = getClass().getResource("/resources/theme.css").toExternalForm();
scene.getStylesheets().add(css);
```

### B) Replace AWT clipboard with JavaFX clipboard
```java
// DashboardView.java
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

copy.setOnAction(e -> {
    ClipboardContent content = new ClipboardContent();
    content.putString(c.getPassword());
    Clipboard.getSystemClipboard().setContent(content);
});
```

### C) Safe I/O with try-with-resources
```java
// VaultStorageService.java
try (ByteArrayOutputStream byteStream = new ByteArrayOutputStream();
     ObjectOutputStream out = new ObjectOutputStream(byteStream)) {
    out.writeObject(credentials);
    String encoded = Base64.getEncoder().encodeToString(byteStream.toByteArray());
    String encrypted = CryptoService.encrypt(encoded, key);
    try (FileWriter writer = new FileWriter(VAULT_FILE)) {
        writer.write(encrypted);
    }
}
```

### D) User-visible auth errors instead of silent failures
```java
// LoginView.java (inside login action)
if (!auth.verifyPassword(password.getText())) {
    new Alert(Alert.AlertType.ERROR, "Invalid master password.").showAndWait();
    return;
}
```

### E) Define serial version for persisted model
```java
// Credential.java
private static final long serialVersionUID = 1L;
```

### F) Decouple forced exit from service logic
```java
// AuthService.java
public boolean shouldLockout() {
    return failedAttempts >= 3;
}
```
Handle lockout decision in UI layer with alert + stage close.

## 7) Clarification questions (needed to avoid assumptions)
1. Should failed login attempts persist across app restarts, or reset every launch?
2. Do you want security question recovery flow implemented in UI, or removed from auth data model?
3. Should credential passwords be revealable in UI (toggle show/hide), or always masked?
4. Is cross-platform packaging a hard requirement now (JAR/DEB/Windows bundle), or is local IDE run enough?
5. Should backups remain simple file copies, or be versioned with metadata and restore support?

## Assumptions explicitly made
- Assumption: current persistence intentionally uses Java serialization.
- Assumption: single-user local desktop usage (no multi-user concurrency requirements).
- Assumption: no external DB/web synchronization is expected yet.
