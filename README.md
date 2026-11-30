# Let's Get Infisical

IntelliJ plugin that injects secrets from [Infisical](https://infisical.com) into run
configurations. It is an unofficial plugin, not affiliated with Infisical.

> **Fork notice:** This is a fork of
> [FabianSanterTUGraz/InfisicalPlugin](https://github.com/FabianSanterTUGraz/InfisicalPlugin)
> (forked from `main` at commit `322f68c`, 2026-09-10). It uses its own plugin id
> (`io.github.foobarbon.infisicalplugin`) and installs side by side with the original. Main
> differences: strictly read-only towards Infisical, self-hosted instances, secret folders and
> JUnit support. See [CHANGELOG.md](InfisicalPlugin/CHANGELOG.md) for everything the fork
> added, changed or removed.

# Plugin Installation & Usage

> **Supported IDEs:** IntelliJ IDEA Ultimate (Gradle/Spring Boot/Maven/Python integration). The
> npm integration additionally needs the bundled NodeJS plugin (already included in IntelliJ IDEA
> Ultimate, and also usable e.g. through WebStorm). The Python integration additionally needs the
> Marketplace plugins **PythonCore** and **Pythonid** (Python support is not automatically
> included in Ultimate and must be installed separately).

## Features

- **Browser-based login:** You log in once through the Infisical web UI; for this, the plugin briefly starts a local callback server (`localhost:8010`) that receives the JWT token.
- **Secure token storage:** The token is stored via the IntelliJ PasswordSafe API, not in plain text.
- **Automatic expiry check:** Before every start, the plugin checks whether the stored token is still valid (JWT expiry). If it has expired, it is discarded automatically and the login option appears again.
- **Environment selection:** A dropdown in the run configuration (or in the Infisical tab for npm) lets you choose the environment (e.g. `dev`, `prod`) per configuration.
- **Secret path:** A **Path** field per run configuration selects the folder inside the environment that secrets are loaded from (default `/`, e.g. `/backend`).
- **Automatic secret injection:** When an enabled run configuration starts (Gradle/Spring Boot, JUnit, Maven, npm/Node, Python or Nx), the secrets of the selected environment are automatically injected as environment variables into the started process — no local `.env` files needed anymore.
- **Disabled by default:** Newly created run configurations have Infisical injection disabled at first; it must be enabled explicitly per run configuration (Gradle/Spring Boot/JUnit/Maven/Python: **Modify options** → tick **Infisical**).
- **Fresh secret fetch on every start:** Before every start of an enabled run configuration, the secrets of the selected environment are fetched directly from Infisical — no local caching between starts, no version comparison. Changes made in the web UI therefore take effect on the next start.
- **Local overrides (`.infisical.local.json`):** For machine-specific paths, individual secret values can be overridden locally without changing the central values in Infisical; these overrides survive an environment switch.
- **Read-only:** The plugin only reads from Infisical. It never creates, changes or tags secrets, environments or tags — so read access to the project is all it needs.
- **Your own values win:** A variable set in the run configuration always takes precedence over the Infisical secret with the same name — see [Which value wins](#which-value-wins-override-priority).
- **Personal override resolution:** Secrets are fetched including personal overrides — a value set individually in the Infisical web app automatically replaces the shared value for the same key when loading.
- **Error handling via notifications:** No selected project/environment, an unreadable `.infisical.json`, an invalid/expired token or HTTP errors from the API lead to an IDE notification instead of a crash or a silent failure. The run/build process is not aborted — it continues without secret injection, exactly as if the plugin were disabled.
- **Settings persisted per run configuration:** Whether Infisical is enabled and which project, environment and path were selected is stored per run configuration and survives IDE restarts (except for Maven and Python, see their known limitations below).

## Installation

1. In the IDE: **File > Settings > Plugins** → gear icon (⚙) at the top right → **Manage Plugin Repositories...**
2. Add the following URL via `+` (one time only):

   https://github.com/foobarbon/InfisicalPlugin/releases/latest/download/updatePlugins.xml

3. In the **Marketplace** tab, search for **Let's Get Infisical** and click **Install**.

4. Restart the IDE and check that the plugin is listed under **Plugins**.

From then on, future updates are detected automatically by the IDE and no longer need to be installed manually.

## Connecting to the Infisical instance

The plugin talks to `https://eu.infisical.com` by default. To use another instance (e.g. Infisical
Cloud US or a self-hosted server), set its URL under **Settings > Tools > Infisical**. Only `https`
URLs are accepted (`http` only for `localhost`); changing the URL logs you out.

To log in, click the **Login** button in the Infisical section of a run configuration. Your
browser opens the Infisical login page, and the plugin stores the token once you have logged in.

## Optional configuration: `.infisical.json`

The plugin does **not** need this file: the Infisical project, environment and path are saved per
run configuration in its Infisical settings. An `.infisical.json` in the project root is only used as a
**default** for run configurations that have no selection of their own yet (e.g. newly created ones),
which is handy when the whole team works on the same Infisical project. The plugin only reads it and
never creates or changes it. The Infisical CLI (`infisical run`, `infisical export`) uses the same file.

Format:
```json
{
  "workspaceId": "...…..-....-....-....-............",
  "defaultEnvironment": "dev",
  "gitBranchToEnvironmentMapping": null
}
```

## Special case: hardcoded machine paths

Some values have the form of a local, machine-specific path (e.g. `C:/Users/...`, `/home/<user>/...`) and therefore have to be set individually for your own machine. For this, you can manually create an additional file named `.infisical.local.json` in the same directory as the `.infisical.json` file. The plugin does **not** create this file automatically — it is a purely manual, optional mechanism for rare local debugging cases; if it does not exist, nothing happens.

The local values take precedence over the values from Infisical — so you can also temporarily override a single value if needed. When you switch environments, the local values are kept and do not need to be entered again when switching back.

The `.infisical.local.json` has the following form:

```json
{
  "TEST_CONFIG_REPOSITORY_ROOT_DIRECTORY": "",
  "TEST_CONFIG_REPOSITORY_OTHER_DIRECTORY": "",
  "TEST_CONFIG_DIRECTORY": ""
}
```

This is a very special use case and should be rare.

> **Note:** This file belongs in `.gitignore` and must never be committed (it contains secrets, like a `.env` file).

> **Caution:** When entering the local values, pay very close attention to the expected format — simply entering the raw path is not always enough. Some projects, for example, expect machine-specific paths as a `file:C:\...` URI instead of a plain path string. Which format is expected depends on how the respective consumer (build tool, framework, script) processes the value — this must be checked per project against the actual file handling, not assumed across the board.

## Which value wins (override priority)

If the same variable name is set in several places, the value from the highest entry in this list
reaches the started process:

1. **The run configuration's environment variables**, including **.env files** attached to a JUnit or
   Spring Boot run configuration. The plugin never overwrites a variable that is already set there,
   even if its value is empty, so `DB_PASSWORD=` (empty) blocks the Infisical secret.
2. **`.infisical.local.json`** (see above): replaces the values downloaded from Infisical, for every
   run configuration of the project.
3. **The Infisical secret**, including your **personal override** set in the Infisical web app.
4. **The operating system's environment** (only if the run configuration passes it on): an Infisical
   secret overrides a variable of the same name that only exists there.

This holds for all supported run types (Gradle, Spring Boot, JUnit, Maven, npm/Node, Python, Nx).
For JUnit, Spring Boot and Gradle it was checked in IntelliJ's bytecode (2025.3.6.1): the run
configuration's variables are copied into the process environment before the plugin's hook runs,
and the plugin only adds names that are not set yet.

## For Gradle/Spring Boot

1. Enable an existing Gradle run configuration: three-dot menu next to the debug icon → **Edit Configurations** →
**Modify Options** → tick **Infisical**.
2. The Infisical section then appears with a **Login** button.
3. **Login** opens the Infisical login page in your browser, where you log in with your credentials.
4. After logging in, choose the project, environment and path from the dropdowns.

Once the plugin is enabled, Gradle projects can be started via **Run** as usual. Local environment files can be deleted completely from the project folder, since the values are now provided by Infisical.

## For JUnit

Enabling works exactly as for Gradle/Spring Boot: open the JUnit run configuration → **Modify options**
→ tick **Infisical** (under **Secrets Management**), then log in and select project, environment and path.

The secrets are passed to the test process as environment variables (`System.getenv(...)`) and are
never saved with the run configuration. Tests started via **Run tests using: Gradle** are Gradle run
configurations; enable Infisical there instead.

## For Maven

Enabling works exactly as for Gradle/Spring Boot: three-dot menu next to the debug icon → **Edit Configurations** → **Modify Options** → tick **Infisical**, then log in and select the environment as usual.

The injected values are available as environment variables of the running Maven process — readable e.g. via `exec-maven-plugin` (`exec:java`), tests (Surefire/Failsafe) or any other plugin that calls `System.getenv(...)`.

> **Known limitation:** For Maven run configurations, whether Infisical is enabled and which environment was selected is currently **not** saved across IDE restarts (unlike Gradle/Spring Boot/npm) — the checkbox has to be ticked again after restarting the IDE.

## For npm

The controls stay the same, but Infisical does not need to be enabled manually; it can be opened directly via the **Infisical** tab next to **Browser / Live Edit**.

After enabling, the steps are the same as for Gradle.
> Running from the terminal via `npm start` is not supported!

## For Python

Prerequisite: the Marketplace plugins **PythonCore** (Python Community Edition) and **Pythonid**
(Python) must be installed and enabled in the IDE — Python support is not automatically
included in IntelliJ IDEA Ultimate.

Enabling works exactly as for Gradle/Spring Boot/Maven: three-dot menu next to the debug icon →
**Edit Configurations** → **Modify Options** → tick **Infisical**, then log in and select the
environment as usual.

The injected values are available as environment variables of the running Python process —
readable e.g. via `os.environ.get(...)`.

> **Known limitation:** For Python run configurations, whether Infisical is enabled and which
> environment was selected is currently **not** saved across IDE restarts
> (unlike Gradle/Spring Boot/npm) — the checkbox has to be ticked again after restarting
> the IDE.

## Error messages

An overview of all error messages of the plugin and what they mean can be found in
[docs/error-messages.md](docs/error-messages.md).

## Development

For contributions to the plugin itself (not just using it):

1. Open the project in IntelliJ IDEA Ultimate as a Gradle project (directory `InfisicalPlugin/`).
2. Start the plugin in a sandbox IDE: `./gradlew runIde`.
3. Run the tests: `./gradlew test`.
4. Run the plugin verifier before every release tag: `./gradlew verifyPlugin`.

CI/CD and the release process are defined in `.github/workflows/ci.yml`: pushing a `v*` tag builds the plugin and publishes a GitHub Release.

### Sandbox with a test project

`./gradlew runIde` starts an empty sandbox IDE. To test a concrete injection (Gradle, npm, Maven,
Python, Nx, ...), start a sandbox that opens a local test project directly:

```bash
./gradlew runIdeWithProject -PsandboxProject=C:/path/to/test-project
```

To avoid typing the path every time, put `sandboxProject=C:/path/to/test-project` into your
`~/.gradle/gradle.properties`. That keeps the machine-specific path out of the repository.

## Further development of the plugin

For a deeper introduction before larger changes (e.g. supporting another language):

- [docs/architecture.md](docs/architecture.md) — a compact, human-oriented overview of the login flow, cache mechanism, API endpoints and injection mechanisms, including a step-by-step guide to connecting another language.

## Technical background: how the plugin hooks into the run processes

The supported run config types (Gradle, native Spring Boot configs, JUnit, npm/Node, Maven, Python, Nx) start their processes internally in fundamentally different ways. That is why the plugin uses a separate, suitable extension point for each type instead of a single generic hook.

### Gradle (`ExternalSystemRunConfiguration`)

A Gradle task is not started as a plain Java process, but delegated to a Gradle daemon via the Gradle Tooling API. There is never a `JavaParameters` object that is eventually translated into a `GeneralCommandLine` — the generic `RunConfigurationExtension` callback `updateJavaParameters` is simply never called by the platform on this path, no matter what `isApplicableFor` returns.

The hook that actually works is therefore `InjectIntoGradleProcess implements GradleExecutionHelperExtension`, registered via the Gradle plugin's own extension point `org.jetbrains.plugins.gradle.executionHelperExtension`. Its `configureSettings(GradleExecutionSettings, GradleExecutionContext)` is called by `GradleExecutionHelper.setupEnvironment()` for every Gradle execution, before the actual Tooling API operation starts. This callback has no reference to the run configuration, and it also runs for project sync, delegated builds and every other Gradle execution. So the selection travels with the execution itself: `InjectSecretsRunConfigListenerJava` (event `processStartScheduled`) puts the run configuration's selection on the run configuration as plain user data, and IntelliJ copies that user data onto the `GradleExecutionSettings` of every execution started from it (`GradleInjectionRegistry`, checked in the 2025.3 bytecode). Executions without it — sync, builds, Gradle tasks from the tool window, other IDE projects — are never injected, and sync (`ExternalSystemTaskType.RESOLVE_PROJECT`) is skipped outright.

Concretely, the `GradleExecutionSettings` object is modified: for every secret, the code calls `settings.addEnvironmentVariable(key, value)`. `GradleExecutionHelper` copies this env map unchanged into the Tooling API build operation, so the values arrive as environment variables in the started Gradle daemon process.

### Spring Boot (`SpringBootApplicationRunConfiguration`)

A native Spring Boot run configuration (i.e. not delegated to Gradle via "Run using: Gradle") starts the compiled main class directly as a Java process. For this, the platform internally builds a `JavaParameters` object, which is then translated into the actual `GeneralCommandLine` — exactly the `JavaCommandLineState` path the generic `RunConfigurationExtension` API is designed for.

`InjectSecretsRunConfigurationExtensionSpringBoot.isApplicableFor(...)` returns `true` for this configuration type, and `isEnabledFor(...)` reads the persisted checkbox from `InjectSecretsSettings`. Because a `JavaCommandLineState` really is run through here, the platform automatically calls `updateJavaParameters(...)` before the final command line is built from the `JavaParameters`. `patchCommandLine(...)` is deliberately left empty — injection works exclusively via environment variables, not via CLI arguments.

Concretely, `javaParameters.getEnv()` is modified — a simple `Map<String,String>` into which the secrets loaded via `Cache.loadSecrets(project, selection)` are written with `putIfAbsent(...)`. The platform passes this map 1:1 as the environment variables of the started Java process. Important: if the same Spring Boot config is run via "Run using: Gradle" instead, this path does not apply, but the Gradle path above does. IntelliJ then runs a generated Gradle run configuration that doesn't carry the Infisical settings, so `InjectSecretsRunConfigListenerSpringBoot` hands the selection over to the next Gradle task execution of the same IDE project (used once, expires after 60 seconds if unclaimed).

### npm / Node (`AbstractNodeTargetRunProfile`)

npm/Node run configs use the more modern "Targets API" of the NodeJS plugin, which also abstracts remote/WSL/Docker execution targets — no `JavaCommandLineState`, no `JavaParameters`. Neither the generic `com.intellij.runConfigurationExtension` nor its `patchCommandLine`/`updateJavaParameters` are ever called for this config type.

The hook here is `InjectIntoNpmProcess extends AbstractNodeRunConfigurationExtension`, registered via the NodeJS plugin's own extension point `JavaScript.nodeRunConfigurationExtension` (see `plugin.xml`, optional dependency `NodeJS` via `withJavascript.xml`). Instead of `updateJavaParameters`, the class overrides `createLaunchSession(...)`, which returns a `NodeRunConfigurationLaunchSession`; the platform calls its `addNodeOptionsTo(NodeTargetRun targetRun)` shortly before the Node process actually starts. `isApplicableFor(...)` returns `true` for all Node configs (so the Infisical tab is always shown); `addNodeOptionsTo` reads the run configuration's own `InjectSecretsSettings` and does nothing unless Infisical is enabled there.

Concretely, the `NodeTargetRun` object is modified: the secrets are added with `putIfAbsent` to a copy of the run configuration's own variables, and `targetRun.setEnvData(EnvironmentVariablesData.create(merged, data.isPassParentEnvs()))` sets the result (the run configuration's "pass parent environment" setting is kept). `EnvironmentVariablesData` is the same type other native IntelliJ run configs use for environment variables; the platform applies it when the Node process actually starts — regardless of whether it runs locally or on a remote target.

### Maven (`MavenRunConfiguration`)

Maven is the one supported type where **not a single** `RunConfigurationExtension` callback fires reliably although it looks like a Java run — and this additionally depends on an IDE registry setting, not just on the configuration type.

Up to IntelliJ 2025.1, `MavenRunConfiguration.getState()` built a `MavenCommandLineState`, which internally creates a `JavaParameters` object and calls `JavaRunConfigurationExtensionManager.updateJavaParameters(...)` as usual — here the generic path would have worked as for Spring Boot. **Since IntelliJ 2025.2, the registry option `maven.use.scripts` is enabled by default**, so `MavenShCommandLineState` is used instead (Maven runs via a generated shell/batch script instead of as a direct Java process). Confirmed by bytecode analysis (`javap -c`) of the `maven.jar` actually bundled with the target IDE version (2025.3.5): `MavenShCommandLineState` calls **no** method of `JavaRunConfigurationExtensionManager` — neither `updateJavaParameters` nor `attachExtensionsToProcess` nor (never anyway) `patchCommandLine`.

The only reliably reachable intervention point is therefore `InjectSecretsRunConfigListenerMaven implements ExecutionListener`, event `processStartScheduled` (fires before `RunProfileState.execute()`, i.e. before any state is built). It directly mutates `config.getRunnerSettings().getEnvironmentProperties()` on the concrete `MavenRunConfiguration` instance, with the secrets loaded for that run configuration's own selection. `MavenShCommandLineState.getEnv()` reads exactly this field (twice, additively via `putAll`, bytecode-verified) when building the final process environment, regardless of whether `MavenCommandLineState` or `MavenShCommandLineState` runs in the end.

**Important:** `MavenRunnerSettings` has no serialization barrier — it is the same object IntelliJ writes to XML when saving the run config. Unlike Gradle/Spring Boot/Node (where transient, never persisted objects are filled), the Maven injection mutates an object that is saved to `.idea/workspace.xml`/`.idea/runConfigurations/*.xml`. To keep secrets off the disk, the listener only adds keys the user has not set themselves (the user's own environment variables are kept, and win on a name clash), remembers exactly which keys it added, and removes them again in `processStarted`/`processNotStarted` — by then the process environment has already been built (`InjectedEnvVars`). This is currently the only option available for IDE 2025.3.5 — a Maven-specific, transient extension point for this does not exist (yet).

Starting with **IntelliJ 2026.1** there is such an EP: `MavenExecutionConfiguratorProvider` (`org.jetbrains.idea.maven.runner.executionConfigurator`), which provides a transient, mutable env map instead of the persistent settings object — much cleaner, but demonstrably not yet included in the `maven.jar` of 2025.3.5/2025.3.6 (verified via `javap` against the JAR actually cached, not just assumed from the GitHub master sources). As soon as the plugin's minimum IDE version is raised to 2026.1+, it should be migrated to this.

### Nx Console (`NxCommandConfiguration`)

Nx Console run configs (`dev.nx.console`, plugin dependency via `withNx.xml`) are a
special case: unlike Gradle/Spring Boot/npm/Maven/Python, `NxCommandConfiguration` does
**not include** the generic "Modify options" mechanism for `RunConfigurationExtension` at all —
so the checkbox and environment dropdown cannot be shown here as for the other types.

`InjectSecretsRunConfigurationsExtensionNx implements RunConfigurationExtension` does exist
(`isApplicableFor(...)` returns `true` for `NxCommandConfiguration`), but according to a code comment
`patchCommandLine(...)` and `updateJavaParameters(...)` are deliberately left empty — an unverified
hypothesis that Nx Console internally uses a `GeneralCommandLine`-based `CommandLineState`.
Without access to the Nx Console source code this could not be confirmed; this class is
currently essentially a placeholder (see the "Known limitations" section in
[docs/architecture.md](docs/architecture.md#8-known-limitations)).

The mechanism that actually works is a **before-launch task** instead of a
`RunConfigurationExtension`:

1. `InjectSecretsBeforeRunTaskProviderNx extends BeforeRunTaskProvider<...>` registers a
   new entry **"Infisical: Inject secrets"** in the "Before launch" list of every
   Nx run configuration (extension point `com.intellij.stepsBeforeRunProvider`,
   `createTask(...)` only for `NxCommandConfiguration`).
2. Since there is no "Modify options" tab, project/environment selection goes through a separate
   dialog: double-clicking the before-launch entry calls `configureTask(...)`, which opens
   `InjectSecretsBeforeRunTaskDialogNx` (login button, project and environment dropdowns and the
   Path folder dropdown `SecretPathComboBox` — the counterpart of the checkbox/dropdown UI of the
   other run types, just as a dialog instead of a tab). The selection ends up in the
   `project`/`environment`/`secretPath` fields of
   `InjectSecretsBeforeRunTaskNx`, which are persisted via their own `readExternal`/`writeExternal`
   — independently of the generic `InjectSecretsSettings` used by the other run types.
3. The actual injection happens in `executeTask(...)`, which runs before every start of the
   Nx run configuration: `Cache.loadSecrets(project, selection)` loads the secrets of the task's
   selection; then they are merged into `NxRunSettings.getEnvironmentVariables()` via
   `InjectedEnvVars.merge` (values set manually in the run config are not overwritten), and the
   added entries are remembered on the `ExecutionEnvironment`.
4. **Cleanup after start:** Because `NxRunSettings` — as with Maven — is part of the persistable
   run config object, saving the configuration after the start would otherwise write the secrets
   in plain text into the run config XML. `InjectSecretsRunConfigListenerNx implements
   ExecutionListener` therefore reacts to `processStarted` (not `processStartScheduled` as for
   Maven/Python) and `processNotStarted`, and removes exactly the entries this run added
   (`InjectedEnvVars.withoutInjected`) from `NxRunSettings.getEnvironmentVariables()` again — so the secrets are only present in the
   run config instance for the short time between preparing the process start and the actual
   process start.

> **Untested:** There are currently no automated tests for the Nx injection (unlike
> `InjectIntoGradleProcessTest`/`InjectIntoNpmProcessTest`) — the behavior has only been traced
> through code review, not backed by a sandbox smoke test or unit tests.

### Python (`AbstractPythonRunConfiguration`)

Python run configs are not a `JavaCommandLineState` — there is no `JavaParameters` object, and
`updateJavaParameters(...)` does not even exist as an overridable method on the relevant
base class. The generic `com.intellij.runConfigurationExtension` used by
Gradle/Spring Boot/Maven also does not take effect in the "Modify options" UI for Python:
the Python plugin defines its own extension point for this,
`Pythonid.runConfigurationExtension` (interface `com.jetbrains.python.run.PythonRunConfigurationExtension`,
base class `RunConfigurationExtensionBase<AbstractPythonRunConfiguration<?>>`) — verified by
bytecode analysis of the `intellij.python.community.impl` module.

`InjectSecretsRunConfigurationsExtensionPython extends PythonRunConfigurationExtension`, registered
under `Pythonid.runConfigurationExtension` (not under `com.intellij`, see `withPython.xml`),
only provides the checkbox/dropdown tab in "Modify options" (`isApplicableFor`,
`isEnabledFor`, `createEditor`). `patchCommandLine(...)` is abstract here and must be
implemented, but is deliberately left empty: according to community reports, the callback is
not reliably called for Python configs in practice.

The actual injection therefore runs — as for Maven — via
`InjectSecretsRunConfigListenerPython implements ExecutionListener`, event
`processStartScheduled`. There, `config.getEnvs()` is read directly, the secrets are merged via
`putIfAbsent` (so that env vars set manually in the run config are not overwritten)
and written back via `config.setEnvs(...)`. Because `config.getEnvs()` is saved with the run config,
the listener removes exactly the keys it added again in `processStarted`/`processNotStarted`
(`InjectedEnvVars`), so secrets are not written to `.idea/workspace.xml`.

**Gradle dependency quirk:** `AbstractPythonRunConfiguration` is not in the Pythonid plugin
itself, but in the base plugin **PythonCore** it depends on — Pythonid only provides the
Pro extras (Jupyter, remote interpreters, profiling). Verified by jar inspection (`jar tf`):
`com/jetbrains/python/run/AbstractPythonRunConfiguration.class` is in
`intellij.python.community.impl.jar` (PythonCore), not in any Pythonid jar. In
`build.gradle.kts`, **both** plugins must therefore be declared:
`compatiblePlugin("PythonCore")` and `compatiblePlugin("Pythonid")`.

## Credits

The key in the plugin icon is adapted from [Lucide](https://lucide.dev) (ISC License,
Copyright (c) Lucide Contributors).
