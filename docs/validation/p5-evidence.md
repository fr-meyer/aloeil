# P5 validation evidence and release gate

## Completed technical validation on `dev`

The P5 engineering work is complete for synthetic data. The project closed P6
without running a private pilot or publishing a release. The representative-device
and intended-user checklists below remain prerequisites for any future pilot.
Physical TalkBack gestures, speech and visual accessibility have no certification.

| Change | Independent review | Hosted validation |
| --- | --- | --- |
| [PR #9](https://github.com/fr-meyer/aloeil/pull/9) merged on 2026-10-21 as `99d9fb0` | [63 of 63 files](https://github.com/fr-meyer/aloeil/pull/9#pullrequestreview-5603090189) at `9421c40`, no findings | [CI on the reviewed head](https://github.com/fr-meyer/aloeil/actions/runs/39633376067) passed |
| [PR #11](https://github.com/fr-meyer/aloeil/pull/11) merged on 2026-11-06 as `95fbfa3` | [14 of 14 files](https://github.com/fr-meyer/aloeil/pull/11#pullrequestreview-5609640398) at `ca6638d`, no findings | [PR CI](https://github.com/fr-meyer/aloeil/actions/runs/39727782811) and [dev CI](https://github.com/fr-meyer/aloeil/actions/runs/42181668561) passed |

The PR #11 review recorded an approved structured verdict. GitHub displayed
it as a comment because the same app opened the PR. Its changes restrict the
synthetic test provider and pluralize counts across all three languages.
The merged tree matches the reviewed source tree.

On `95fbfa352a90842552475689fbe3b9f62412a9f4`, the CI log records 151 API 30
tests starting and finishing. JVM tests, unsigned release assembly, release lint,
debug APK checksums and fresh Room v3 schema verification passed. Each later
candidate needs its own validation. No automated run authorizes installation
on a phone containing personal data.

The dated notes below preserve earlier decisions and failures. Statements about
pending reviews or tests in those notes apply to their respective revisions.

## Historical baseline and follow-up — 2026-10-03

PR 7 baseline is `4d076cbae4a1d95d81f2ee5127739d685821b12a`.
The CSV follow-up in [PR 8](https://github.com/fr-meyer/aloeil/pull/8) is
`70ec1ce1859d606359a0d2306f1b0f70dd405d0d`, a 12-file delta over that baseline.
[PR 9](https://github.com/fr-meyer/aloeil/pull/9) is the combined user-authored
candidate to `dev`, on `aloeil/p5-csv-usability`. It retains the original commit
history, while PRs 7 and 8 remain intact as source evidence. Its initial published
application tree is the same as the tested CSV follow-up; publication metadata
and each later head require their own CI and exact-base/head review evidence.

Signed 0.1.0 was installed on the intended phone on 2026-09-28. On
2026-09-30 the owner confirmed restoration of the original encrypted archive,
then confirmed phone security cleanup complete. The temporary USB keep-awake
setting was independently restored to its recorded original value and read back.
No readings, passphrase, archive contents or device identifier are recorded here.

Earlier PR 7 preparation notes saying “no signed install” describe an earlier
point in that session; this record supersedes that operational status.
The source PRs have not been edited. Owner-reported recovery is not an independent
comparison of every historical record and does not certify a new patch build.
The already-confirmed phone restoration and cleanup need no repeat phone session.

The CSV follow-up corrects the one-hour cache documentation, explains the
cache before first sharing, preserves non-sensitive save feedback through Activity
recreation, and adds synthetic review/transfer coverage at 2× EN/FR/KO.
History date/load errors now expose assertive live-region semantics. These
semantics do not validate physical TalkBack gestures, pronunciation, or spoken
announcement cadence. The follow-up has its own successful automated evidence
below; those results do not certify physical-device or intended-user acceptance.

Local checks for this follow-up: `git diff --check` passed; Python XML parsing
passed for all nine resource/manifest XML files; EN/FR/KO resource IDs and
positional-format placeholders matched (with the intentional `app_name`
fallback), and all 23 string references in the new test exist.

[Android CI run 36673921277](https://github.com/fr-meyer/aloeil/actions/runs/36673921277),
attempt 1, passed for PR 8 head `70ec1ce1859d606359a0d2306f1b0f70dd405d0d`.
The actual `refs/pull/8/merge` checkout was
`98f225fce0aba4d8a5edbc01e1330b4f68bd379e`, whose tree
`dd6a3857c900544df293487a4c0976970b793278` equals that head's tree.
Kotlin compilation and the synthetic JVM task passed; the API-30 console recorded
71 tests starting and finishing, and the workflow completed successfully. No
individual JUnit report was uploaded, so this count comes from the console and
workflow result. The workflow also uploaded the matching synthetic debug APKs
and checksums. No artifact was downloaded or installed on the owner's phone.

Android tests did not run locally: this Mac has JDK 8, no Android SDK and no Gradle
distribution/dependency cache. The unchanged GitHub workflow supplies JDK 17,
Gradle 8.11.1, SDK/build-tools 35 and the API-30 emulator. No local toolchain was
downloaded. For every new candidate head, record the new workflow run and actual
merge checkout; earlier green results are evidence for their recorded head only.
The existing CI command is:

```sh
./gradlew --no-daemon :app:testSyntheticDebugUnitTest :app:pixel2api30DebugAndroidTest -Pandroid.testoptions.manageddevices.emulator.gpu=swiftshader_indirect
```

### PR 9 review and corrective validation

[CI 198](https://github.com/fr-meyer/aloeil/actions/runs/37097391397), attempt 1,
passed on `23fc4e7cdafd8f36cb819837e6681c93945d7039`. Its actual merge checkout
`38256c09e411af658a48092b05e3d322a5f161fa` has the same source tree,
`84ae10c632f86247e142ad3a741982890f60a443`. The console records 72/72 API-30
tests completed, zero skipped and zero failed. JVM checks, unsigned release
assembly/lint, debug artifact retention and fresh KSP schema capture passed.
The archive preview regression holds a synthetic provider read, attempts a queued
password edit, and confirms that the original password still restores the fixture.
These results validate that head only, without a phone installation or health data.

The [named review of that head](https://github.com/fr-meyer/aloeil/pull/9#pullrequestreview-5399123154)
is terminal **changes requested**. One broker invocation finished at
2026-10-03 05:12:14 UTC. All six native sessions and its publication claim were
positively terminal, and PR 9 was returned to draft. Eight raw findings were
preserved; their published counts and blocking flags match the raw responses.
The broker reports 83/83 files and six/six chunks. A separate recorded-input audit
found three malformed JSON prompts and five hashes differing from the qualified
plan. Visible paths and inventories match, but unchanged source-input integrity
has not been certified. The shared review route must reconcile that discrepancy
before a future approval is relied upon; no check color waives this gate.

Two claimed missing assertion imports are false positives: `assertExists` and
`assertDoesNotExist` are member methods of
[AndroidX's `SemanticsNodeInteraction`](https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-test/src/commonMain/kotlin/androidx/compose/ui/test/SemanticsNodeInteraction.kt),
and the exact-head CI compiled these test files successfully. Adding imports for
nonexistent extensions would introduce a build failure.

Source inspection confirmed four issues being corrected: CI lacked a tracked
schema-byte comparison; composition-owned mutations could lose their UI result
after committing during recreation; unknown startup/verification errors could
offer destructive reset; and draft recovery could delete a newer checkpoint.
The corrective candidate retains mutation work/state in memory across recreation,
offers non-destructive Retry for unclassified startup failures, conditionally
clears only the examined draft, and checks fresh compiler bytes against the
tracked schema. Its new deterministic synthetic regressions and complete candidate
still require their own Android CI and exact-base/head named review.
Schema/version, crypto formats, migrations, permissions, dependencies and signing
are unchanged. History filtering cost at the supported maximum and singular count
wording are preserved nonblocking follow-ups, not claimed completed acceptance.

## Intended-user acceptance before any future pilot

Record only pass/fail and wording or navigation feedback; do not collect readings,
archives, passphrases or screenshots of personal history.

1. Confirm comfortable eye selection, device-range wording, entry/correction and
   History/filter/detail navigation with the intended tonometer workflow.
2. On a separate synthetic test profile, check readable/reachable controls at large
   text, including History, archive and CSV screens. If TalkBack is used, assess
   physical gestures, pronunciation and announcement cadence separately from
   automated semantic checks.
3. Accept the storage boundary: payloads are encrypted, but SQLite IDs, counts,
   revisions, tombstone IDs and retry timing remain visible metadata. The current
   build relies on the phone lock; a separate app lock is future scope.
4. Confirm the chosen encrypted-backup location and separate passphrase custody,
   without disclosing either secret or file contents. Recovery is already
   owner-confirmed; another restore is not required for this checklist.
5. Understand that CSV is plaintext, chooser cancellation does not erase its cache
   immediately, scheduled cleanup can be delayed, and local clearing cannot revoke
   recipient/provider copies. Sharing remains a deliberate choice.
6. Obtain separate consent before a new private pilot, replica or new CSV recipient.
   Resolve pilot feedback before merge/release; restoration alone is not that consent.

## Automated evidence to record at the exact pull-request head

| Area | Test or inspection | Required result |
| --- | --- | --- |
| Capture and integrity | `CaptureFlowDeviceTest`, `ReadingRepositoryDeviceTest` | Start, save, correct, undo, and confirmed delete preserve only the intended current fact; transactions, revisions, tombstones, retries, interruption and restart do not duplicate or resurrect data. |
| Keyboard navigation | `KeyboardNavigationDeviceTest` | Tab and Shift+Tab reach adjacent controls without changing numeric, note or passphrase input; verify the actual device at its maximum font setting. |
| Saved history | `HistoryRestartDeviceTest`, history JVM fixtures | A saved and finished reading is selectable after reopening the database; eye/date filters and graph/list transformations retain exact facts. |
| Backup and restore | Repository device tests and synthetic archive fixtures | Fresh-profile restore, v1–v4 compatibility, wrong passphrase, malformed archive, duplicate and deleted IDs, and history preservation follow the documented rules. |
| Export and sharing | Synthetic CSV JVM fixtures, `CsvSaveCancellationDeviceTest`, `ReviewTransferLocaleDeviceTest` and UI inspection | CSV escaping, formula protection, date/eye fields, disclosure before first share, synthetic cancel/clear states, completed-save recreation and subsequent cancellation follow the documented rules. |
| Review/transfer accessibility | `ReviewTransferLocaleDeviceTest` | At 2× EN/FR/KO on a narrow viewport: History filters/detail, archive password/error and CSV actions are reachable; targets meet 48 dp; errors/results expose appropriate live regions. This does not certify speech or physical gestures. |
| Installed privacy | `InstalledPrivacyDeviceTest` | Merged app has no Internet permission and no automatic Android backup; share provider is private and grants only temporary URI access. |
| Build | GitHub Actions API 30 managed emulator and JVM suite | All tests pass on the exact PR head; record run URL and head SHA before claiming a gate. |

The automated suite cannot prove that a particular phone, screen reader, file provider, or caregiver workflow works. Record every failed check with reproduction steps and the corrected exact-head build. Do not store screenshots, logs, archives, or CSV files containing real readings in GitHub or CI.

## Release validation follow-ups

The partial PR 9 model response identified two nonblocking evidence gaps:
debug-only CI and missing tracked Room schema JSON. It did not complete or approve
the combined PR. CI 195 at PR 9 head
`277845d0d6a56afc708c367effedf64363c9a5b6` passed Kotlin/JVM, 71 API-30 tests,
unsigned release assembly and release lint. Its actual checkout `b336b1f` has the
same tree as that head. It retained debug APK/checksum files only, so it does not
close the compiler-generated schema retention gap. CI 196 subsequently passed
on `51192faec1b4799acf320d9ff1d420a62178eee4`, including 71 API-30 tests, unsigned
release/lint and the new schema capture. Each result is specific to its own head.

Before a release claim, obtain a successful `:app:assembleRelease :app:lintRelease`
run alongside the existing synthetic suites at the new exact candidate head.
Do not suppress lint failures to obtain a green result. Unsigned release assembly
checks build inputs; it does not validate signing, installation or physical use.

`ReadingDatabase` currently has `version = 3` and `exportSchema = true`; KSP writes
schemas to `app/schemas`. The genuine version-3 compiler JSON from CI 196 is now
retained unchanged in
[`app/schemas/org.aloeil.app.data.ReadingDatabase/3.json`](../../app/schemas/org.aloeil.app.data.ReadingDatabase/3.json).
The existing device tests construct version-1 and version-2 databases and check
their migrations to version 3. They provide migration evidence without claiming
a compiler-generated historical schema inventory.

The workflow's compiler-evidence capture first requires a tracked version-3
baseline, removes only `app/schemas/org.aloeil.app.data.ReadingDatabase/3.json`, then runs
`./gradlew --no-daemon --no-build-cache --rerun-tasks -Pksp.incremental=false :app:kspReleaseKotlin`.
The deliberate regeneration avoids accepting an old file or cached task output
as a new compiler export. A byte comparison against `HEAD` fails if the compiler
output drifts from that committed baseline. It also fails on missing/invalid JSON, a database version
other than 3, missing identity/entities, or an event/checkout SHA mismatch. It
retains the original JSON bytes, checksum and selected provenance in the separate
14-day `aloeil-room-schema-v3` artifact; no reading data or database file is used.

After a successful new-head run, verify the artifact ID/digest and expiry, its
`3.json.sha256`, run/attempt and actual checkout/tree against the Actions log and
GitHub commit metadata. For a PR, also match the recorded source head/base to the
exact candidate and merge parents. Confirm the generation command ran successfully
without `UP-TO-DATE` or `FROM-CACHE` for `:app:kspReleaseKotlin`, and match all four
source-input hashes to that checkout. Check database version, identity and
table/index definitions against the unchanged source before retaining the reviewed
compiler output in version control. Artifact upload alone is not that review.
CI 196's genuine compiler output has passed those checks. The schema artifact
`11091932575` contains only `3.json`, `3.json.sha256` and `provenance.json`; its ZIP
SHA-256 is `8ca2e7b0533a2215b3e07c54904954f328746f38e867d47c47a8a361dc616f2c`.
The unchanged JSON is 7,359 bytes with SHA-256
`97905c7f7f5b0c496ae45b8fba2a01d5fd60ebf95abf8fce2afaebe26662be9a`
and Room identity `195835d8eb5b2ca7f8900f94d406a576`. Its
[origin record](room-schema-v3-provenance.json) is copied byte-for-byte from the
artifact. It identifies run `36704919379`/attempt 1, source head `51192fa`, and
actual merge checkout `915ed82e793cd39f06dd8645454372c88b5d49f0`; that checkout's
tree `974f97b3d5e0b22df4b95530155fa25207c4c1b2` matches the source head. The
forced KSP invocation executed without `UP-TO-DATE`/`FROM-CACHE` and succeeded in
20 seconds. The full CI job passed in 9m53s.

The four source-input hashes match that tree. All seven entities, exact table/index
DDL, field affinities/nullability/defaults, primary keys, absence of foreign keys,
and the ordinary ascending outbox index were checked against source annotations
and empty in-memory SQLite structure. No reading rows or device database were
opened. These files preserve compiler output; no JSON was generated locally or
reconstructed from an APK. Their provenance records the origin build, rather than
claiming a future commit generated its own baseline. The baseline-retention
candidate passed CI 197 on `2017707` and CI 198 reproduced the same schema bytes
at `23fc4e7`. The origin record remains unchanged; later builds do not become the
baseline's origin. Complete exact-base/head named-review approval remains open.
Current compilation cannot recreate versions 1 and 2: recover those from their
matching historical source/toolchain only if a separate historical-schema check
is undertaken. Never fabricate snapshots or change a database version to obtain
one. No migration, entity, storage behavior, dependency or signing change is
needed for this preparation.

Android documents [compiler export and version-control retention](https://developer.android.com/training/data-storage/room/migrating-db-versions#export-schemas).
The repository's pinned Room version remains unchanged; no newer Room API or
dependency from that guide is adopted here. No later head is validated until it
has its own CI, independent review and complete exact-base/head named-review
evidence, including inspection of raw coverage and findings. Shared reviewer
repair remains a dependency; publishing compiler evidence does not waive that
gate.

## Synthetic device build handoff

For the representative-device checks, download `aloeil-synthetic-validation-debug` from the successful GitHub Actions CI run for the exact PR head under test. The artifact contains the debug APK, its matching instrumentation-test APK, and SHA-256 checksums and expires after 14 days. Compare the APK checksum before installing it on the test device, and record the run URL, commit SHA, device model, Android version and locale in the acceptance notes. The debug APK is a test build, not a release build.

The matching instrumentation APK can run the synthetic suite on an authorized USB-connected phone. Run it only on a fresh test installation: recovery fixtures reset Aloeil app data. Remove the test APK afterward so its synthetic picker/provider cannot affect normal file selection. Passing instrumentation still does not prove TalkBack speech, an actual file provider, or intended-user acceptance.

Use labelled synthetic readings throughout the checklist. Keep pass/fail notes and reproduction steps, without reading values or personal health data. A new commit requires a new run and a new device acceptance record.

## Representative-device acceptance checklist

Use labelled synthetic readings on the intended Android phone and at least one non-Samsung configuration. Record the model, Android version, app commit, locale, and whether TalkBack was on. Store only pass/fail notes, without reading values or identifying health data.

1. In English, French and Korean, complete start → eye → numeric or device range state → optional note → review → save → finish; repeat with two eyes and multiple sittings. Confirm no diagnostic, threshold, treatment, or alarm language.
2. At normal, 2× and maximum supported font size, with the keyboard open and a narrow viewport, verify every heading, field, action, error and saved state is visible and reachable. Check the 48 dp targets and contrast requirements in `docs/ux/accessibility-localization-validation.md`.
3. With TalkBack and keyboard or switch access, verify heading-first focus, eye names and selection state, mmHg and error announcements, correction, undo, delete confirmation, history list and chart equivalent, backup and share actions. Count repeated success/error announcements.
4. Force close after entering a draft and after a committed save; reopen. Confirm the draft remains marked unsaved, the saved item remains available through history, and a retry does not duplicate it. Repeat after finishing a sitting.
5. Save an encrypted archive to a user-chosen location. Recreate the Activity during the save, confirm the write completes, and inspect the resulting file; discard any file left incomplete by a force-stop. On a fresh app profile, restore with the passphrase, recreate the Activity during restore, and compare every synthetic reading, sitting, revision, note and deletion marker without duplicates. Try a wrong passphrase and corrupt file; neither may change existing phone data. Keep file and passphrase separately.
6. Export CSV and open the preview before saving or sharing. Inspect the actual destination file and recipient chooser. Confirm that plaintext is only created after the user's action and that old share cache can be cleared. Test cancellation at each step.
7. Inspect the installed app and device settings for network permission, automatic backup, analytics, logs and crash reporting. Check that the encrypted local database still exposes random IDs, row counts, revision numbers and retry timing as metadata. Have the intended user accept that residual metadata explicitly.
8. Rehearse a lost-phone scenario and a rollback to the previous build using synthetic data. Confirm the chosen archive can restore on a fresh profile and document any version incompatibility or recovery limitation.

## P6 private-pilot gate

Before any real reading: the intended user must separately consent to collection on their phone, accept the local storage and residual metadata model, understand where an encrypted backup and passphrase will be kept, and choose whether and with whom to share a CSV. Their own device must pass the checklist above. A small private pilot can then test actual usability; capture feedback without putting readings in repository, CI, public issues, logs or the GCP server. Release is blocked until pilot findings are resolved and a new exact-head validation record passes.

Save start race: CSV, encrypted export and restore consult the process-owned StateFlow value before interpreting Idle as process interruption. The held CSV provider regression asserts that saving remains disabled and no interruption message appears before and after Activity recreation.

CSV cleanup cancellation: JobScheduler stop cancels the owned coroutine, cleanup checks cancellation between deletions, and completion is gated by the active job identity on Main. A stopped-cleanup regression leaves the remaining files for retry and verifies repeated cleanup is harmless.

## Historical review and local follow-up

The [fresh named review](https://github.com/fr-meyer/aloeil/pull/9#pullrequestreview-5399588623)
for head `7f02d94143e67ff99814729dd35adfd3ffa846f3` against base
`46387a23621c1b8787d487cfa0ced23b1b2b3787` completed on 2026-10-03 with all
86 files in seven complete chunks. All seven native sessions and the publication
claim are terminal. Its seven raw findings are preserved in the published
structured findings, including four marked blocking. The result is changes
requested; the PR has returned to draft. This is coverage evidence, not approval.

[CI 199](https://github.com/fr-meyer/aloeil/actions/runs/37100962953) succeeded at
that same source head: Android test compilation, a synthetic API-30 suite starting
and finishing 91 tests, unsigned release assembly/lint, and fresh compiler-schema
guards. The merge checkout `984092a3a1a4d14754ce90c96502d5da4b28fa45` has the
same tree `7710c6dda1c7321ffe89733b03776480506d2bdd`. Individual test XML was not
retained, so the count is based on the console and successful suite. Its generated
schema reproduces the tracked baseline byte-for-byte. These results apply only
to that head and cannot validate this follow-up before its own CI run.

Three import blockers claim that `assertExists` and `assertDoesNotExist` are
missing Compose extensions. The successful exact-head Android compilation
contradicts that claim; AndroidX declares those APIs as members of
[`SemanticsNodeInteraction`](https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-test/src/commonMain/kotlin/androidx/compose/ui/test/SemanticsNodeInteraction.kt).
The linked current API source is supporting evidence, not a downloaded snapshot
of the pinned dependency. No invalid extension imports or review-gate waiver
are introduced. The established named reviewer must adjudicate the evidence.

The archive finding identifies redundant buffers at the existing 16 MiB
plaintext limit. The claimed 64–80 MiB Android peak and heap exhaustion were
not reproduced. The compatible local correction removes plaintext/ciphertext
clones from encryption/decryption and caps buffer growth without lowering
accepted sizes or changing archive versions 1–4, headers, authentication or
cryptographic parameters. Authenticated plaintext is still parsed only after
GCM verification. Exact-limit and oversized synthetic Android regressions are
prepared; logged heap snapshots will be observations, not a proof of peak
memory or a guarantee for every supported device.

The other local corrections clear stale Finish/Undo retry messages, preserve
the originating screen when deletion is canceled, and retire cleanup jobs for
deleted CSV cache files while allowing the executing cleanup job to finish
normally. Synthetic regressions cover these paths. They have not yet run at a
new head. No physical-device test, signing, distribution, installation or pilot
is implied. A new exact-head CI run and complete named-review approval are
required before this follow-up can close the review gate. Broker execution
must use the coordinated owner-approved route; no old claim is reopened or
waived.

Abandoned correction regression: changing eye, going Back, then correcting a numeric value preserves the saved eye. Each newly chosen correction resets fields from the committed reading; numeric correction also uses the committed eye. Real Galaxy Tab and Shift+Tab passed at Samsung maximum 2.0x; Compose key tests explicitly establish keyboard input mode before direct key injection.

## Historical review of 7a41242 and prepared remediation

[CI 200](https://github.com/fr-meyer/aloeil/actions/runs/37109230526) passed for
`7a4124242cb13c482abbb72e8f0a1bd37e4fc8ff`: Android compilation, 105 synthetic
API-30 tests starting/finishing, unsigned release assembly/lint and fresh KSP
schema guards. The actual merge checkout
`759a0fdc68baee117801852a05e8150b523ccd23` has that head's tree
`9f15f99254a2d8e89a448009e0d377ed14516068`. Individual test XML was not retained.
The [named review](https://github.com/fr-meyer/aloeil/pull/9#pullrequestreview-5399898993)
completed with changes requested, 89/89 files in seven complete chunks and seven
preserved findings. All seven native sessions and publication are terminal; this
is full coverage evidence, not approval. Two assertion-import claims again
contradict exact-head compilation and the member APIs described above.

The prepared correction keeps Continue disabled after an oversized numeric edit
until an accepted edit or explicit range selection clears the error, and guards
an already queued action. Undo distinguishes storage failure from absent prior
history. Synthetic regressions cover those states, retries and recreation.
Archive recreation now exercises the same disposal effect used by the transfer
screen, including owned-buffer preservation and unowned-buffer erasure. This
does not simulate a real file picker or a complete restore-screen lifecycle.

The test-only CSV provider restricts file/control access to its own UID or the
expected target application's UID with a matching signature. Synthetic Binder
tests exercise target access and rejection of an unrelated shell caller; no
release provider or manifest permission is added. Repository and DAO decoding
and resealing clear independently owned decrypted byte arrays in `finally`,
including exceptions and cancellation. Tracked synthetic AES-GCM tests check
zeroing and unchanged caller nonce, ciphertext and AAD. Immutable model strings
remain in memory; this does not guarantee JVM heap erasure.

These new regressions require their own exact-candidate Android CI and independent
review. Existing CI 200 does not validate them. Database annotations, migrations,
schema/version, cryptographic formats, dependencies, signing and actor policy
remain unchanged. Complete exact-head named approval and representative-device
and intended-user acceptance remain separate gates. No new phone access or
installation is part of this remediation; the earlier user-confirmed S24
restoration and security cleanup remain complete.
