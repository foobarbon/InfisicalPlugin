# Releasing

Releases are built by GitHub Actions (`.github/workflows/ci.yml`) when a `vX.Y.Z` tag is pushed.
The workflow runs the tests and the plugin verifier, checks that the tag matches `version` in
`InfisicalPlugin/gradle.properties`, builds the plugin zip and publishes a GitHub Release with:

- the plugin zip,
- `updatePlugins.xml`, so users can add
  `https://github.com/foobarbon/InfisicalPlugin/releases/latest/download/updatePlugins.xml`
  as a custom plugin repository and get updates automatically,
- release notes taken from the matching section of `InfisicalPlugin/CHANGELOG.md`.

## Steps

Run in `InfisicalPlugin/`, on an up-to-date `main`:

1. Set the new version in `gradle.properties`, e.g. `version=0.1.0`.
2. Move the `[Unreleased]` changelog entries into a section for that version:
   `./gradlew patchChangelog`
3. Check locally: `./gradlew test verifyPlugin`
4. Commit and tag:
   ```bash
   git commit -am "Release 0.1.0"
   git tag v0.1.0
   git push origin main v0.1.0
   ```

If the tag and `gradle.properties` disagree, or the changelog has no section for the version, the
build job fails before anything is published. Delete the tag (`git push origin :refs/tags/v0.1.0`
and `git tag -d v0.1.0`), fix the cause and tag again.

The plugin's IDE range (`since-build`/`until-build`) is set in `build.gradle.kts` and is copied
into `updatePlugins.xml`. When raising `untilBuild`, also add the new IDE to `pluginVerification`.
