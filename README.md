# Aloeil

Aloeil (*à l’œil*) is a private, local-first journal for home eye-pressure readings.

It is **not** a medical device, diagnosis tool, or treatment system. It does not talk to tonometers: users enter readings manually, so the app can work with any home tonometer.

## Product direction

- Installed Android app with French, English, and Korean as the initial languages, with very large touch targets
- Several measurements per eye in one sitting
- History and graphs that show recorded facts without diagnostic colouring or thresholds
- The phone is the live copy; an optional encrypted replica must never be required to save
- A future optional app lock is planned but is not implemented in the current build; access currently relies on the phone's lock screen
- Open source under Apache-2.0; user data is never part of this repository

## Privacy and safety

Development and tests use synthetic values only. Never commit real readings, health records, credentials, backup exports, device identifiers, or private deployment details.

See [the approved product and privacy baseline](docs/product-privacy-baseline.md).

## Project status

The Android implementation and synthetic validation are complete on `dev`.
[PR #9](https://github.com/fr-meyer/aloeil/pull/9) integrated the validation work.
[PR #11](https://github.com/fr-meyer/aloeil/pull/11) restricted the test provider
and updated English, French and Korean count wording. The [validation record](docs/validation/p5-evidence.md)
links the reviewed commits and Android test results.

The private pilot and public release are outside the completed scope. Any future
pilot requires representative-device checks, intended-user acceptance and separate
consent. The earlier signed installation does not qualify later builds.

## License

[Apache License 2.0](LICENSE)
