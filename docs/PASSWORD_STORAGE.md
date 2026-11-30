# Password storage

Staff sign-in passwords are stored as PBKDF2 records (`PBKDF2WithHmacSHA256`,
600,000 iterations per the current OWASP Password Storage Cheat Sheet, 16-byte
salt, 256-bit derived key), serialized as
`pbkdf2$<iterations>$<base64 salt>$<base64 hash>` in `administrators.password_hash`.
Hashing is one-way; rows upgraded from a pre-hashing database are rewritten on
first successful sign-in and are then unreadable by older app versions.

## Persisted write-site inventory

Seven sites write password material to persistent storage (the table lists
each one). All of them hash before writing; verification lives in
`PasswordsTest`, `DataAuthenticateTest`, `GymRulesHelperAuthTest`, and
`CliStaffAddFlowTest`.

| Site | Path | What persists |
|---|---|---|
| GUI staff add | `StaffController` (add flow) | hash of the typed password |
| GUI staff reset | `StaffController` (reset flow) | hash of the new password |
| CLI staff add | `FacilityAdminCliMenu.openStaffAdminMenu` option 1 | hash of the typed password |
| CLI staff edit | `FacilityAdminCliMenu.openStaffAdminMenu` option 3 | hash of the new password (blank keeps current) |
| Demo seeding | `SampleDataSeeder.seedRecords` (also used by `DemoSeeder`) | hashes of the four documented demo accounts |
| Legacy upgrade (GUI) | `Data.authenticate` | hash replacing a pre-hashing raw value after one successful verify |
| Legacy upgrade (CLI) | `GymRulesHelper.authenticate` | hash replacing a pre-hashing raw value after one successful verify |

Related notes:

- `TaShowcaseRunner.test04DuplicateUsername` constructs an account with a raw
  value only to prove the duplicate-username rejection; the insert fails and
  nothing persists.
- `.ser` backups (`GymBackupSnapshot` via `SerializationUtil`) serialize
  `Administrator` rows including the stored PBKDF2 records. Treat backup
  files as sensitive.
- Never print stored records or typed passwords to logs, consoles, or prompts.
