<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# InfisicalPlugin Changelog

This plugin is a fork of [FabianSanterTUGraz/InfisicalPlugin](https://github.com/FabianSanterTUGraz/InfisicalPlugin),
forked from its `main` branch at commit `322f68c` (2026-09-10). The sections above
`0.0.0` list only what the fork added, changed or removed. `0.0.0` is not a release of the fork: it
holds the original changelog at fork time, unchanged.

## Unreleased

## 0.1.1 - 2026-11-30

### Changed

- Supported IDE range extended from 2025.3 only to 2025.3 through 2026.3 (builds 253 to 263);
  the plugin verifier checks each of these versions

## 0.1.0 - 2026-11-30

### Added

- Configurable Infisical instance URL (Infisical Cloud EU/US or self-hosted) under
  Settings > Tools > Infisical; only `https` is accepted (`http` only for `localhost`)
- Secret path per run configuration: a folder tree dropdown selects the folder inside the
  environment that secrets are loaded from, also in the Nx before-launch dialog
- Secret injection into JUnit run configurations
- The Infisical project is selected automatically when only one is available
- "Open settings" action on Infisical error notifications
- "Log in" and "Edit run configuration" actions on the "not logged in" notification at the start
  of a run; "Log in" also on the "Invalid or expired token" notification
- Info icon opens the selected folder in the Infisical web app
- Tooltips on the Login buttons
- Release notes of GitHub Releases are taken from this changelog; a release fails if its tag does
  not match the project version

### Changed

- New plugin icon (run triangle with a key), with a dark-theme variant
- Plugin renamed to "Let's Get Infisical"; plugin id, Java package and vendor moved to
  `io.github.foobarbon.infisicalplugin`. This is a new plugin id, so it installs side by side with
  the original; Infisical settings saved in existing run configurations are not picked up and must
  be selected again.
- Project, environment and path are saved per run configuration; `.infisical.json` is optional,
  only read as a default and never written
- Gradle secret injection is tied to the run that asked for it. Previously, after one
  Infisical-enabled run, every later Gradle sync, delegated build or Gradle run in any open
  project received that run's secrets. Now only task executions started from an
  Infisical-enabled run configuration are injected (Spring Boot "Run using: Gradle" included),
  and no run type shares its selection with another.
- Python and Maven secrets are added only for the start of the process and removed again, so they
  no longer end up in the saved run configuration (`.idea/workspace.xml`); variables set by the
  user win over Infisical secrets
- The login token is kept in memory and preloaded at IDE start, so opening run configurations no
  longer reads PasswordSafe on the UI thread
- The login callback server waits until a real token arrives and stops after 5 minutes; port
  conflicts are explained in the notification
- The Infisical options in run configurations are a titled group under "Secrets Management" in
  Modify options
- All UI text, documentation and CI messages are in English
- Supported IDE range limited to 2025.3.x (build 253), the version the plugin is verified against
- Build tooling updated (Gradle 9.8.0, IntelliJ Platform Gradle Plugin 2.19.0, JUnit 5.14.4)
- Version numbering restarts at 0.x for the fork

### Removed

- All write operations against Infisical: the "Create a new environment", "Overrides" and
  "Access control" buttons with their dialogs, and the server-side `specificpaths` tagging. The
  plugin is now strictly read-only towards Infisical.
- Unused machine identity (universal auth) client and unused metadata endpoint
- abuscom-specific content: GitLab pipelines, the hard-coded abuscom instance and organization,
  internal notes and screenshots

### Fixed

- "Infisical" appeared twice in Modify options of Spring Boot run configurations
- Malformed login tokens are treated as invalid instead of throwing an exception
- The environment list never loaded in a project without `.infisical.json`

## 0.0.0 - 2026-09-10 (upstream at fork point)

### Added

- Browser-based login flow with secure token storage via IntelliJ PasswordSafe
- HTTP client for the Infisical REST API to fetch secrets by project/environment/path
- Secret injection into Gradle, Spring Boot, and npm run configurations
- Settings UI with environment picker and login/logout action
- Automatic secret refresh on environment switch
- GitLab CI pipeline (build, test, plugin verifier)
- Setup documentation in README (CLI installation, abuscom instance connection, `.infisical.json`)

### Fixed

- Invalid/expired token handling now shows notifications instead of crashing
- Environment dropdown not refreshing after login or with an expired cached token
- HTTP callback server port leak during login
- Plugin verifier compatibility issues in `plugin.xml`

### Changed

- Renamed package/module to the real namespace (`com.abuscom.infisicalplugin`)
- Removed built plugin artifacts from version control
