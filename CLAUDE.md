# Context for Claude

InfisicalPlugin — IntelliJ Platform plugin that injects secrets from Infisical into run
configurations (Gradle, Spring Boot, JUnit, Maven, npm/Node, Python, Nx).

## Your role

- Develop, review and debug the IntelliJ plugin (Java, Gradle).
- Refactor where it improves the code, and write tests for new and changed behavior.
- Maintain the plugin's documentation and changelog, and write release notes for GitHub Releases.

## Project rules

- The plugin is **read-only** towards Infisical: never add calls that create, update, delete or tag
  anything on the Infisical server.
- Gradle project lives in `InfisicalPlugin/`; run `./gradlew test` and `./gradlew verifyPlugin`
  there before a release.
- Architecture overview is described in `docs/architecture.md`.
- Error messages are specified in `docs/error-messages.md`.

## TODOs

See `TODO.md`.
