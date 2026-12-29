# Private update 0.1.2

Use this candidate in place of 0.1.1 for validation. The package remains
`org.aloeil.app` and the version code advances to 3. There is no migration,
archive format change or new permission.

- If a backup passphrase exceeds 1,024 characters, the app clears the field.
  Enter the intended passphrase again before saving or opening a file.
  If an earlier export followed a rejected paste, preserve that file and the
  original installation. Verify access in the preview before relying on it.
- Notes longer than 1,000 characters require an accepted edit or an explicit
  choice to keep the displayed text before review.
- Recovery no longer promises that nothing was deleted when a reset may have
  removed local data. Keep an independent encrypted backup before any reset.
- Clearing a temporary CSV remains available if the reading list cannot load.
  Copies already saved by recipients or providers remain outside the app.

## Qualification

CI checks a synthetic update from the original 0.1.0 source (code 1) to
0.1.2 (code 3) on API 26 and 35. Old-code readback uses a disposable build
with test-only code 4. The test never downgrades an installed app.
The API 30 suite covers rejected edits, reset feedback, CSV cleanup and a
round trip through the synthetic picker. CI does not hold the permanent key.

Preserve the original encrypted backup and its separately held passphrase.
Some dense older files may exceed the [archive limits](archive-materialization-budget.md).
Keep signed files outside GitHub. Before live use, check the signed pair
on a separate data-free device and complete the [device, accessibility and
consent checklist](p5-evidence.md#representative-device-acceptance-checklist).
Stop on a failed update or restore. Never uninstall the personal copy as a
workaround. Resolve any pilot findings before stable release.
