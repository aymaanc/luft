# Releasing Luft

Releases are made by hand and signed with one key. Android only installs an update signed with the same key as the version on the phone, so keep the key and its password backed up, and never commit them.

1. Add a section for the version to `CHANGELOG.md`.
2. Build both engines (see the README), then run the tests and lint.
3. Build with the key in the environment: `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, and `CT_VERSION=1.2.3` for the version, then `sh gradlew assembleFullRelease assembleLiteRelease`.
4. Try both APKs on a phone, as an update over the previous version.
5. Tag the commit `v1.2.3` and attach both APKs to a GitHub release, with their SHA-256 checksums.
