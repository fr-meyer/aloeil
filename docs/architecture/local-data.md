# Local data and recovery

## On-phone facts

Opening a sitting is transactional and permits at most one open sitting.
Repeating the ID of the open sitting is idempotent. Starting a different
sitting while one is open fails. Finished sitting IDs cannot be reused.

A successful save commits a reading and a retryable outbox row in one Room
transaction. The phone remains authoritative and saving never waits for the
network. A caller reserves the reading ID before saving. Repeating a save
with the same ID and content returns the same row. A conflicting reuse fails.

The encrypted reading payload contains the sitting ID, event time, eye,
exact decimal text or a device range state, original time-zone ID, optional
note, and creation/update audit times. Numeric values are stored as entered
after digit and decimal-separator normalization, without rounding, clinical
thresholds, or diagnosis. Range states are distinct facts and never
converted to guessed numbers. A correction retains its prior encrypted
payload and stable reading ID, increments the revision, and records an
operation ID for retry safety. Undo creates a further revision.

Room stores current and prior reading payloads, sittings and draft checkpoints
encrypted with AES-256-GCM using an Android Keystore key. Random IDs, row
counts, revision numbers, correction links, deletion markers, outbox attempt
counts and retry timing remain visible in SQLite.

CSV exports contain plaintext. Sharing a CSV creates a temporary file in
the app's cache. Clearing that cache cannot remove files the user saved
elsewhere or copies a recipient has already made.

The app does not contain analytics, a crash reporter, or its own
network permission. Android Auto Backup is disabled. Explicit backup and
data-extraction rules exclude app files from cloud and device-to-device
transfer, including Android 12 and later. The Android Keystore key cannot
be exported to a new phone. A transferred database without it would be
unreadable. Recovery on a new phone uses the user-chosen encrypted archive
and passphrase instead.

A damaged unsaved draft can be discarded with a warning while saved data
remains available. If a saved encrypted row cannot be read at startup, the
app blocks normal capture, history and import. Reading an encrypted row
never creates a replacement for a missing Keystore key.

The recovery screen leaves the unreadable database untouched unless the
user explicitly confirms a reset in a separate step. A successful reset
closes and deletes the local database and its SQLite auxiliary files, removes
the old app key, and restarts with an empty profile. The user can then import
a separately saved encrypted archive with its passphrase. Reset permanently
removes local readings, drafts and deletion markers. If database deletion
fails, the app keeps the key. If key cleanup fails after deletion, the app
reports that the database was already deleted.

A confirmed delete transaction erases the reading, previous encrypted
versions, correction operations, and pending outbox entries. It retains
only a random reading ID. The marker stops an older archive
from silently restoring the reading on that phone. It does not erase copies
in backup files the user previously saved. Import never deletes an existing
phone reading. An incoming deletion marker for an active phone reading is
ignored. Unrelated missing records in the same archive can still be restored.

Room schema version 2 added deletion markers to version 1. Version 3 removes
the plaintext deletion timestamp while keeping every marker ID. A synthetic
device test checks both migrations and preserves encrypted rows and correction
history. Portable v4 archives retain their original wire format but write a
zero in the former timestamp slot and discard timestamps from older v4 files.

## Portable backups

The user chooses a file through Android's document picker and supplies a
passphrase of at least 12 characters. The archive uses an independently
derived AES-256-GCM key. The Android Keystore key never leaves the phone.
The app authenticates and validates the whole file before a transactional
import. The preview reports reading, sitting, and deletion-marker counts.
The chosen file provider may move or delete the archive later, so writing it
does not mark a reading as having a confirmed replica. The export screen confirms
that a file write completed, while the reading screen states that no
separate replica has been confirmed.

Archive version 4 contains current readings, sittings, complete prior
revision/operation history, and deletion markers. Draft checkpoints stay
on the phone. Restore supports formats 1–4 subject to authentication,
validation and resource limits. Version 1 has no recoverable correction
history, so its last recorded value becomes the restored baseline at
revision 1.

### Archive limits

The app limits authenticated plaintext to 16 MiB and each section to 100,000
items. Before decoding records it also checks an aggregate budget of 1,600,000
[work units](../validation/archive-materialization-budget.md) across all
sections. These units count model objects and text fields. They do not measure
heap usage. Version 4 export checks the same aggregate budget.

Some dense archives accepted by earlier builds can exceed this budget even
when each section and the file size are within limits. A rejected import
leaves phone data unchanged. Keep the original archive intact and retain
its passphrase separately. Recovery of an over-budget archive requires a
separately approved compatible recovery route.

### Restore behavior

Restore adds missing readings and deletion markers. Existing
readings are never replaced. An incoming deletion marker for an active phone
reading is ignored, while unrelated missing records can still be restored.
An existing phone tombstone prevents an old backup from restoring that ID.
For an existing ID, restore compares the shared revision payloads and
correction-operation IDs. If one copy has later compatible corrections, the
phone's current reading is kept and unrelated missing readings can still be
added. A sitting with the same start may be open in one copy and finished in
the other. The phone's current state is kept. Divergent shared reading,
sitting, or correction history aborts the entire restore without changing
phone rows. An archive that would add another open sitting also fails
atomically, so an imported sitting cannot replace the phone's current
capture session. A sitting whose archive readings are all suppressed by
local deletion markers is not re-created.
Finish the current sitting or restore on a fresh profile before importing
an archive with a genuinely open sitting.

A backup can be opened on a fresh profile only with both the file and its
passphrase. A user must keep them separately. The file provider may sync
the encrypted file. Aloeil does not upload it automatically. The MVP uses
user-chosen encrypted files and no automatic private replica.
This follows the approved local-only default. A future automatic replica
would require its own privacy, destination, and deployment decision.

## Remaining acceptance

CI uses synthetic JVM fixtures and an API 30 emulator for Room transaction,
restart, migration, archive, correction, and deletion tests. The
[release update rehearsal](ci-github-actions.md#release-update-rehearsal)
checks saved data across updates on API 26 and 35 emulators. A
representative synthetic recovery drill is already recorded for the P5 baseline,
and the owner confirmed original-archive restoration on 2026-09-30. Those
completed recovery checks are not routine work to repeat on the owner's phone.
The [device and intended-user checklist](../validation/p5-evidence.md#representative-device-acceptance-checklist)
still requires accessibility testing and explicit acceptance of residual
metadata by the intended user. A future automatic replica would need its
own tests for revision matching and unavailable or empty destinations.
Real health readings are excluded from development and tests.
