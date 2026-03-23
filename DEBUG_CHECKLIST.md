# Debug Checklist

## Setup and environment
- Verify Java and JavaFX versions are compatible.
- Launch app from a clean directory and from packaged mode (not only IDE).
- Confirm read/write permissions for working directory files.

## Startup flow
- Delete `auth.dat` and `vault.dat`; start app.
- Confirm setup screen appears.
- Create auth with valid inputs.
- Restart app and confirm login screen appears.

## Authentication
- Enter correct master password: dashboard should open.
- Enter incorrect password once: verify explicit error message.
- Enter incorrect password 3 times: verify intended lockout behavior and UX.
- Test empty password submission handling.

## Vault CRUD
- Add credential with normal values.
- Add credential with empty service/user/password; verify validation.
- Add credential with long strings and special characters.
- Delete a credential and confirm persistence after restart.
- Search by service and username, case-insensitive.

## Crypto and persistence
- After add/delete, confirm `vault.dat` changes.
- Verify app can reopen and decrypt vault with same master password.
- Verify wrong master password cannot decrypt vault.
- Corrupt `vault.dat` manually and verify graceful error handling.

## Backup behavior
- Trigger backup when `vault.dat` exists; ensure file created in `backup/`.
- Trigger backup when `vault.dat` is missing; verify non-crashing error path.
- Validate backup filenames include timestamp and are unique.

## UI and responsiveness
- Resize window to minimum and larger dimensions; inspect layout breakage.
- Open Add dialog repeatedly; verify no positioning/focus anomalies.
- Rapidly type in search field; ensure no lag/freezes.
- Perform add/delete under large credential set; watch UI thread responsiveness.

## Clipboard and platform
- Copy password and paste into external app.
- Repeat on different platforms if supported (Linux/Windows/macOS).
- Confirm clipboard API does not crash in headless/limited desktop environments.

## File/resource safety
- Check no open file handles remain after save/load/backup operations.
- Confirm streams are closed on exception paths.
- Validate app behavior on read-only filesystem.

## Regression checks after fixes
- Re-run all authentication, CRUD, and backup tests.
- Re-test startup CSS loading from packaged artifact.
- Re-test old vault compatibility if model class changes (serialization).
