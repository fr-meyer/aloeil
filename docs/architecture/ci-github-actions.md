# GitHub Actions CI builder

The [CI workflow](../../.github/workflows/ci.yml) runs on pull requests and
pushes to `dev` and `main`. Each job uses a fresh GitHub-hosted Ubuntu 24.04
runner, the declared JDK and Android SDK, and the repository's Gradle wrapper.
The OpenClaw VM and GCP storage do not build the app. Record a successful run
for the exact candidate head before using a workflow change as validation evidence.

## Tests and schema verification

The `unit-tests` job has a 45-minute budget. It runs
`:app:testSyntheticDebugUnitTest` and the managed API 30
`:app:pixel2api30DebugAndroidTest` suite. It also builds the unsigned release
variant and runs `:app:lintRelease` to check release-specific inputs.

CI creates its own emulator and uses synthetic data. It also builds debug app
and instrumentation APKs for separately authorized validation on a fresh test
profile. The tests can reset app data. Never run them on the owner's restored
installation.

The job removes the tracked Room `3.json` from its checkout and forces
`:app:kspReleaseKotlin` with build-cache reuse and KSP incremental processing
disabled. It compares the regenerated schema with the tracked file and records
the run and attempt, checkout and tree, PR head and base where applicable,
generation command and source hashes. The schema describes structure only
and contains no reading rows.

CI 195 at `277845d` retained only debug APKs and checksums. CI 196 at
`51192fa` retained the compiler output now tracked at
`app/schemas/org.aloeil.app.data.ReadingDatabase/3.json`. The
[artifact origin](../validation/room-schema-v3-provenance.json) records the
original build. [Later builds](../validation/p5-evidence.md#completed-technical-validation-on-dev)
reproduced the schema. Versions 1 and 2 have migration tests but no
reconstructed compiler snapshots.

## Release update rehearsal

The `release-update` job has a 40-minute budget. It builds the candidate and
a pinned baseline from source. The [release checks](../../.github/scripts/check-release.py)
verify APK alignment, the packaged manifest and the checkout, then record
the unsigned candidate's checksum and provenance.

The [update test](../../.github/scripts/test-update.sh) signs separate test
copies with a disposable key. On fresh API 26 and 35 emulators, it saves a
synthetic reading in the baseline, updates in place, verifies the reading,
saves a second reading and checks both after restart. It then verifies that
the baseline code can read both records when rebuilt with a higher test-only
version code. This checks data compatibility. An ordinary downgrade and the
permanent signing identity remain untested by this job.

## Retained artifacts

All three uploads use `actions/upload-artifact@v6` with 14-day retention.

| Artifact | Contents |
| --- | --- |
| `aloeil-synthetic-validation-debug` | Debug app and instrumentation APKs with SHA-256 checksums |
| `aloeil-room-schema-v3` | Regenerated `3.json`, SHA-256 checksum and `provenance.json` |
| `aloeil-release-unsigned` | Unsigned release APK, SHA-256 checksum, packaged `manifest.xml` and `provenance.json` |

The workflow requests read-only repository contents access. It never receives
the permanent signing key or uploads the disposable release test copies.
The unsigned APK needs separate private signing before installation. CI does
not publish a release, deploy the app or connect to the owner's phone.

## Action runtimes

Checkout, Java setup and Gradle setup use v5. Android setup uses v4.
These actions and the upload action target Node.js 24. Gradle and the Android
build use JDK 17.

## Pinned build inputs

| Input | Pin |
| --- | --- |
| JDK | Eclipse Temurin 17 LTS via `actions/setup-java` |
| Gradle | 8.11.1 via `gradle/wrapper/gradle-wrapper.properties` |
| Gradle binary SHA-256 | `f397b287023acdba1e9f6fc5ea72d22dd63669d59ed4a289a29b1a76eee151c6` |
| Android Gradle Plugin | 8.10.0 |
| Kotlin and Compose compiler plugin | 2.2.10 |
| Android compile/target SDK | 35 |
| Android build tools | 35.0.0 |

`gradle/wrapper/gradle-wrapper.jar` is the official Gradle 8.11.1 wrapper binary. Its published SHA-256 is `2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046`. `gradle/actions/setup-gradle` validates wrapper JARs and provides the Gradle dependency cache in CI.

Android's [command-line build guide](https://developer.android.com/build/building-cmdline)
documents variant-specific assembly and separate release signing. Its
[lint guide](https://developer.android.com/studio/write/lint#commandline)
explains how to invoke `lintRelease` explicitly for that variant.
