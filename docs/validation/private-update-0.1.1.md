# Private update candidate 0.1.1

Aloeil keeps the package `org.aloeil.app` and increments the Android version
code from 1 to 2. This candidate includes the integrated history, correction,
archive recovery and CSV fixes since the original 0.1.0 build, plus localized
counts. Storage remains on the phone. The update adds no network permission,
new data destination or separate app lock.

## Qualification

The existing API 30 suite exercises the debug variant, including locale,
accessibility, recovery and integrity tests. A separate CI job builds an
unsigned release, checks the packaged manifest and alignment, and signs
temporary copies with a fresh CI-only key. On new API 26 and 35 emulators
it saves a synthetic range entry on the [0.1.0 source](https://github.com/fr-meyer/aloeil/commit/4d076cbae4a1d95d81f2ee5127739d685821b12a),
updates in place, checks history, saves the opposite eye and restarts.
For a compatibility check it then installs the older source rebuilt with
test-only code 3 and checks both entries. No production key enters CI.

This checks the release code paths with a disposable identity. It does not
prove a physical device update with the permanent signature, certify spoken
accessibility or permit an in-place downgrade. Never distribute the test
fallback. For another version, advance the candidate and fallback codes in
the checks together and choose the appropriate source baseline.

## Private signing and acceptance

Use the unsigned artifact from the passing merged commit. Verify its digest,
source tree, checkout, manifest and APK checksum against the run. Sign only
the verified APK with the existing private signer. Verify alignment, the
signature and the public certificate fingerprint against the 0.1.0 record.
Keep signing material, signed files and personal data outside GitHub.

Before a live update, test the signed pair on a data-free representative
device. A mismatched signing identity or a failed upgrade is a stop condition.
Keep the installed copy and its data intact. Do not uninstall or reset it to
force an update. Preserve the original encrypted backup and a separately
held passphrase. Test recovery on a fresh synthetic profile. Some dense older
archives can exceed the [current materialization limit](archive-materialization-budget.md)
even though the file format is unchanged. Preserve an unimportable original
and arrange compatible recovery before proceeding.

The [device and consent checklist](p5-evidence.md#representative-device-acceptance-checklist)
still applies. Record only non-sensitive pass/fail results. Private signing
does not start a pilot or authorize sharing, a public release or promotion
to the stable branch.
