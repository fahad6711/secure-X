# SecureX Password Manager

## What this is
SecureX is a desktop JavaFX password manager. It stores credentials in an encrypted local vault (`vault.dat`) protected by a master password, with optional encrypted file backups in `backup/`.

## Application type
- Java desktop app using JavaFX (`javafx.controls`)
- Single-process monolithic app with package-level separation

## Features
- First-run setup for master password + security Q/A
- Login with master password
- Add/search/delete credentials
- Random password generation
- Temporary password reveal (`Hold` interactions)
- Copy password to clipboard
- Backup encrypted vault file with metadata index
- Restore vault from backup snapshots

## Project structure
- `src/app`: app entrypoint
- `src/ui`: JavaFX views and dialogs
- `src/auth`: master auth and key derivation
- `src/crypto`: AES-GCM and PBKDF2 helpers
- `src/service`: vault domain logic
- `src/storage`: persistence model and encrypted storage
- `src/backup`: backup export logic
- `src/security`: password generator

## Requirements
- Java 17+ (recommended)
- JavaFX SDK matching your JDK

## How to run
If you already have `securex.jar` and JavaFX available:

```bash
java --module-path /path/to/javafx-sdk/lib \
  --add-modules javafx.controls \
  -jar securex.jar
```

Run from source (example, Linux/macOS):

```bash
mkdir -p out
javac --module-path /path/to/javafx-sdk/lib --add-modules javafx.controls -d out $(find src -name "*.java")
java --module-path /path/to/javafx-sdk/lib --add-modules javafx.controls -cp out app.SecureXApp
```

## Usage
1. First run: create master password, security question, and answer.
2. Login with master password.
3. In dashboard: search, add credentials, copy password, or delete entries.
4. Click `Backup` to copy encrypted `vault.dat` into `backup/`.

## Data files
- `auth.dat`: password/answer hash records + salts + security question
- `vault.dat`: encrypted serialized credential list
- `backup/*.enc`: encrypted vault snapshots
- `backup/backup_index.tsv`: backup metadata (filename, timestamp, size, SHA-256)

## Current known limitations
- Style sheet uses file path (`file:src/resources/theme.css`), fragile after packaging.
- UI still performs file/crypto operations on JavaFX thread for now.
