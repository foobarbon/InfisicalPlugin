# System Architecture — InfisicalPlugin

**TL;DR:** IntelliJ plugin that fetches secrets from an Infisical instance and automatically
injects them as environment variables into run configurations. Login goes through the browser,
the token is stored securely in the OS keychain, and secrets are fetched fresh on every run start
(no cache between starts). Injection
into the target process is **implemented differently per language/runner** — details in the
last section, which shows how to connect another language.

## 1. High-level overview

```mermaid
flowchart LR
    subgraph IDE["IntelliJ IDEA"]
        UI["Run config editor<br/>(checkbox + environment dropdown)"]
        Cache["Cache<br/>(loads secrets per run)"]
        TM["TokenManager<br/>(singleton, JWT)"]
        Inject["Injection mechanism<br/>(different per run config type)"]
    end

    Browser["System browser"]
    Infisical["Infisical server<br/>(URL from Settings > Tools > Infisical)"]
    KeyStore["OS keychain<br/>(IntelliJ PasswordSafe)"]
    Process["Started process<br/>(Gradle daemon / Node / Java process / Maven / Python / Nx)"]

    UI -- "Login click" --> Browser
    Browser -- "Login form" --> Infisical
    Infisical -- "POST JWT (localhost:8010)" --> TM
    TM -- "Store token" --> KeyStore
    TM -- "Read token" --> Cache
    Cache -- "GET /api/v4/secrets" --> Infisical
    Cache -- "Secrets map" --> Inject
    Inject -- "Set env variables" --> Process
```

## 2. Component overview

| Component | Responsibility | Key class(es) |
|---|---|---|
| **Login** | Browser-based login, receive the JWT, store it securely | `LoginUser`, `LoginCallBackServer`, `TokenManager` |
| **Settings** | IDE-wide Infisical server URL (cloud or self-hosted) | `InfisicalAppSettings`, `InfisicalSettingsConfigurable` |
| **HTTP client** | Generic REST client for the Infisical API | `InfisicalHttpClient` |
| **Secrets access** | Read projects, environments, folders and secrets from Infisical (read-only) | `SecretClient`, `CurrentEnviroments`, `FolderClient` |
| **Cache** | Load the secrets for one run's selection, apply `.infisical.json` defaults and `.infisical.local.json` overrides | `Cache`, `SecretSelection` |
| **Injection** | Inject secrets as env variables into the respective run process | `InjectIntoGradleProcess` + `GradleInjectionRegistry`, `InjectIntoNpmProcess`, `InjectSecretsRunConfigurationExtensionJUnit`, `InjectSecretsRunConfigurationExtensionSpringBoot`, `InjectSecretsRunConfigListenerMaven`, `InjectSecretsRunConfigurationsExtensionPython`, `InjectSecretsRunConfigListenerPython`, `InjectSecretsBeforeRunTaskProviderNx`, `InjectSecretsRunConfigListenerNx` |
| **UI** | "Infisical" option in the run config (Modify options / tab), project, environment and path dropdowns, login button | `InjectSecretsSettingsEditor`, `InjectSecretsSettings`, `InjectSecretsRunConfigurationExtension` (Gradle UI only) |
| **Error handling** | Central notification creation, detect auth errors | `ErrorNotifier` |

## 3. Login flow in detail

```mermaid
sequenceDiagram
    participant User
    participant Plugin as Plugin (IDE)
    participant Browser
    participant Infisical as Infisical server
    participant Keychain as OS keychain

    User->>Plugin: Click "Login"
    Plugin->>Plugin: starts local HTTP server (127.0.0.1:8010)
    Plugin->>Browser: opens login URL with callback_port=8010
    User->>Infisical: enters credentials in the browser
    Infisical->>Plugin: POST localhost:8010 { JTWToken, email }
    Plugin->>Keychain: store JWT (PasswordSafe)
    Plugin->>Plugin: stop local server
    Note over Plugin: All UI parts waiting for login<br/>are notified via TokenChangeListener
```

Important: there is **no refresh token**. When the JWT expires (checked purely on the client side
via the `exp` claim, no signature check), it is deleted automatically and the user has to go
through the browser login again.

## 4. Fetching secrets & cache

- Project, environment and path are saved **per run configuration** (`InjectSecretsSettings`).
  An optional **`.infisical.json`** in the project root (`workspaceId`, `defaultEnvironment`,
  created e.g. by `infisical init`, committed, not a secret) only provides defaults for run
  configurations without a selection of their own. The plugin never writes it
  (`Cache.readInfisicalJsonDefaults(...)`). Without a selection and without defaults, a run fails
  with "No Infisical project/environment selected" (`MissingSelectionException`).
- An optional **`.infisical.local.json`** (not committed) allows per-developer overrides
  for secrets whose value is machine-specific (e.g. a local file path).
- On every run start, the secrets of the run's selection are fetched fresh from Infisical
  (`Cache.loadSecrets(project, selection)`, including personal overrides). Nothing is cached
  between starts, so changes in the web app take effect on the next start. Each injection point
  passes its own run configuration's selection; there is no shared selection between runs.
- The environment selection comes from the run config's dropdown; `defaultEnvironment` from
  `.infisical.json` is only used if the run config has none.
- Secrets are loaded from one folder of the environment: the **Path** field of the run
  config (default `/`). Sub-folders below it are not loaded (no `recursive`).

## 5. API endpoints

The plugin is **read-only** towards Infisical: it never creates, updates or tags secrets,
environments or tags. The only `POST` is the local login callback on `localhost:8010`.
All calls below go to the Infisical server.

| Method & path | Purpose |
|---|---|
| `GET /api/v4/secrets?projectId=&environment=&secretPath=` | Load secrets including values |
| `GET /api/v1/projects` | List the user's projects (incl. `orgId` for dashboard links) |
| `GET /api/v1/workspace/{projectId}` | List of available environments |
| `GET /api/v2/folders` (fallback `GET /api/v1/folders`) | Folders of an environment, for the Path dropdown |

All calls go to the base URL configured under **Settings > Tools > Infisical** (default
`https://eu.infisical.com`) with `Authorization: Bearer <jwt>`.

## 6. Secret injection into the target process

This is the part that needs the most explanation: depending on the run config type, IntelliJ starts the
target process in completely different ways — so a single, generic hook is not
enough.

| Run config type | How the process is started | Injection point in the plugin |
|---|---|---|
| Java / Spring Boot | Directly via `GeneralCommandLine`/`ProcessBuilder` | `RunConfigurationExtension.updateJavaParameters(...)` |
| JUnit | Directly as a Java process (`JavaTestFrameworkRunnableState.createJavaParameters` calls `JavaRunConfigurationExtensionManager.updateJavaParameters`, bytecode-verified against 2025.3.5) | `RunConfigurationExtension.updateJavaParameters(...)` → `javaParameters.getEnv()` (transient, never persisted); `withJUnit.xml`, optional dependency on the bundled `JUnit` plugin |
| Gradle | Via the Gradle Tooling API (no real `GeneralCommandLine`) | `GradleExecutionHelperExtension.configureSettings(...)`; only for task executions that carry an Infisical selection (`GradleInjectionRegistry`), never for sync or unrelated builds |
| npm / Node.js | Via the newer "Targets API" | `JavaScript.nodeRunConfigurationExtension` → `NodeTargetRun.setEnvData(...)` |
| Maven | Since IDE 2025.2, by default via a generated shell/batch script (`MavenShCommandLineState`), which calls **no** `RunConfigurationExtension` hook (bytecode-verified against 2025.3.5) | `ExecutionListener.processStartScheduled` → `MavenRunnerSettings.setEnvironmentProperties(...)` |
| Python | Direct process, but no `JavaParameters` object, and according to community reports `patchCommandLine(...)` is not reliably called for Python configs | `ExecutionListener.processStartScheduled` → `config.setEnvs(...)` (merged via `putIfAbsent`), removed again in `processStarted` |
| Nx Console | Third-party plugin (`dev.nx.console`), does not include the generic "Modify options" mechanism at all — `patchCommandLine`/`updateJavaParameters` remain unused stubs | `BeforeRunTaskProvider` ("Infisical: Inject secrets") → `NxRunSettings.setEnvironmentVariables(...)`, then cleanup via `ExecutionListener.processStarted` |

The obvious generic SDK path (`patchCommandLine`) only works **for Java-like
processes** — Gradle and Node.js start their processes differently and therefore need their own,
language-specific extension point. Maven is the special case: it *looks* like the Java case
(historically builds a `JavaParameters` object), but behaves completely differently depending on the IDE version and an internal
registry flag (`maven.use.scripts`) — details in
[README.md](../README.md#maven-mavenrunconfiguration). Python also looks like the Java case,
but `patchCommandLine` does not fire reliably there in practice, so — as with Maven — the plugin
falls back to an `ExecutionListener`. Nx Console is the most unusual case so far: there is
**no** Modify options integration at all, and the injection runs entirely through a
before-launch task instead of a `RunConfigurationExtension` callback — details in
[README.md](../README.md#nx-console-nxcommandconfiguration).

### 6.1 Gradle in detail

**Why this hook.** Gradle runs go through the Gradle Tooling API, so there is no
`GeneralCommandLine` and `patchCommandLine` never fires. Writing into the run configuration's own
env (`ExternalSystemRunConfiguration.getSettings().setEnv(...)`) does reach the process, but that is
the live, persisted object: the secrets would show up in the dialog and in `.idea/workspace.xml`.
`GradleExecutionHelperExtension.configureSettings(...)` (EP
`org.jetbrains.plugins.gradle.executionHelperExtension`, `withJavaTooling.xml`) instead gets a
`GradleExecutionSettings` object built per execution; `GradleExecutionHelper.setupEnvironment()`
copies its env into the Tooling API operation afterwards.

**Which execution gets the secrets.** The hook runs for *every* Gradle execution (sync, delegated
builds, tool window tasks, other open projects) and has no reference to a run configuration.
`GradleInjectionRegistry` decides:

- Only `ExternalSystemTaskType.EXECUTE_TASK` is considered; project sync (`RESOLVE_PROJECT`) is skipped.
- **Gradle run configurations:** `InjectSecretsRunConfigListenerJava.processStartScheduled` puts the
  selection (`SecretSelection`, or null when disabled) on the run configuration as *plain* user data.
  IntelliJ copies it onto the execution's settings, so only executions started from that run
  configuration carry it. A separate plain key is needed because `InjectSecretsSettings` is
  copyable user data, and `ExternalSystemExecutionSettings` is a plain `UserDataHolder` whose
  copyable map key (`UserDataHolderBase.COPYABLE_USER_MAP_KEY`) is private.
- **Spring Boot "Run using: Gradle":** `GradleBaseApplicationEnvironmentProvider` runs a generated
  Gradle run configuration without our settings. `InjectSecretsRunConfigListenerSpringBoot` hands the
  selection over once to the next Gradle task execution of the same IDE project; a native Spring
  Boot start discards it, an unclaimed one expires after 60 s.

**Verified with `javap -c` against IDE 2025.3.6.1** (re-check when raising the minimum IDE version):
`ExternalSystemExecuteTaskTask`'s constructor calls `ExternalSystemRunConfiguration.copyUserDataTo(task)`
(whole user map); its `doExecute()` calls `putUserDataTo(executionSettings)` before `executeTasks(...)`;
`GradleTaskManager` passes that same `GradleExecutionSettings` instance into `GradleExecutionContextImpl`;
`GradleExecutionContext.getTaskId().getType()` exists with `RESOLVE_PROJECT`/`EXECUTE_TASK`.

**Limits.** With "Build using Gradle, run using IntelliJ", the Gradle build before a Spring Boot start
can take the hand-off (secrets in that one build's env; the run itself loads its own). Not yet
confirmed in a live IDE for every Gradle run type (run, debug, tests via Gradle).

## 7. Supporting a new language — step by step

This section is the entry point when the plugin is to be extended with another language (PHP, Python, Go,
Ruby, .NET, ...).

### Step 1 — Find out how the target run config starts its process

This decides which of the following cases applies (the diagram answer is only the
first indication — case D below can cut across any of the three branches):

```mermaid
flowchart TD
    A["New language X"] --> B{"Does the run config start<br/>a real OS process<br/>via GeneralCommandLine?"}
    B -- Yes --> C["Case A: generic path<br/>(simplest case)"]
    B -- No, runs via<br/>a build tool/tooling API --> D["Case B: own<br/>extension point needed<br/>(like Gradle)"]
    B -- No, uses the<br/>newer Targets API --> E["Case C: own<br/>Targets extension needed<br/>(like Node.js)"]
```

- **Case A (most common case, e.g. many PHP/Python CLI run configs):** It is enough to extend the
  existing generic extension point — no new infrastructure needed.
- **Case B (like Gradle):** You have to find the build-system-specific extension point of the respective
  plugin (usually only discoverable by decompiling the plugin JAR, since it is not
  publicly documented).
- **Case C (like Node.js):** You have to find the framework-specific "Targets API" extension of the
  respective plugin.
- **Case D (like Maven, rarer but tricky):** The obvious generic path (case A)
  looks suitable at first glance, but still does not work — depending on the IDE version
  and internal registry flags. Up to IDE 2025.1, Maven really did build a `JavaParameters` object
  (→ case A), but since 2025.2 it runs by default via a generated shell script
  (`MavenShCommandLineState`), which no longer calls any `RunConfigurationExtension` hook.
  **So before implementing, always verify via `javap -c` against the plugin JAR actually bundled
  with the target IDE version which hook is really called** — do not
  assume it from the GitHub master sources, which can differ from the compiled version
  (example: the EP `MavenExecutionConfiguratorProvider` exists in the master branch, but is missing from the
  `maven.jar` of IDE 2025.3.5/2025.3.6). If case D applies, often only an `ExecutionListener`
  (`processStartScheduled`) remains, which mutates the concrete RunConfiguration directly — only acceptable if
  its internal settings object is read live (not copied) by the actual
  process-building logic; verify that via bytecode too, do not assume it.
- **Case E (like Nx Console, rarer):** The target plugin does not include the generic
  "Modify options" mechanism for `RunConfigurationExtension` at all — so there is
  no tab in which the checkbox/dropdown could be shown, no matter what `isApplicableFor(...)`
  returns. In this case, only a **`BeforeRunTaskProvider`**
  (`com.intellij.stepsBeforeRunProvider`) remains: it registers its own entry in the
  "Before launch" list of the run configuration; double-clicking it (since there is no
  Modify options tab) can open a custom `DialogWrapper` for project/environment selection.
  The actual injection then runs in this provider's `executeTask(...)`, not in
  `patchCommandLine`. Important: if the env variables object of the target run config (like
  `NxRunSettings`) is part of the persistable run config instance, an additional
  `ExecutionListener.processStarted` hook must remove the injected keys again after the start,
  so they are not written into the run config XML if the configuration is
  saved afterwards (see [README.md](../README.md#nx-console-nxcommandconfiguration)).

### Step 2 — Concrete implementation for case A (standard case)

1. Create a new extension class (copy `InjectSecretsRunConfigurationExtension` as a template).
2. Extend `isApplicableFor(...)` with the new run config class (verify the class name beforehand via the
   docs or the plugin SDK of the target language, do not guess).
3. Implement `patchCommandLine(...)`: load the secrets with
   `Cache.getInstance().loadSecrets(config.getProject(), InjectSecretsSettings.getOrCreate(config).toSelection())`
   and add them with `putIfAbsent` to `cmdLine.getEnvironment()`.
4. Pass the selection to the injection point directly, never through a shared field: a hook that
   gets the run configuration reads its `InjectSecretsSettings` itself. Only if the hook has no
   reference to the run configuration (like Gradle), carry the selection along with the execution
   (template: `GradleInjectionRegistry`).
5. Create your own `withXyz.xml` (template: `withJavaTooling.xml`) and hook it into `plugin.xml`
   as an optional dependency:
   ```xml
   <depends optional="true" config-file="withXyz.xml">plugin.id.of.the.target.language</depends>
   ```
6. In `build.gradle.kts`, add the matching `bundledPlugin("...")` or Marketplace dependency to the
   `intellijPlatform { }` block, so the new API classes are available at compile time.
7. **Reuse** the UI, do not rebuild it: simply have `createEditor()` return `new InjectSecretsSettingsEditor()`
   — the checkbox/dropdown logic is already generic.
8. Add tests analogous to `InjectIntoGradleProcessTest`/`InjectIntoNpmProcessTest`.

### Step 3 — Cases B and C

There is no shortcut here: the matching extension point of the respective language plugin must
be found first. The approach for this (decompiling the plugin JARs, searching for
key terms such as `ExecutionHelperExtension`, `LongRunningOperation`, `TargetEnvironment`, then
`javap -c` against the JARs of the target IDE version) is shown for Gradle in
[section 6.1](#61-gradle-in-detail); it works the same way for any other build tool.

## 8. Known limitations

- One Infisical instance at a time (configurable IDE-wide), no multi-instance support.
- No automatic token refresh.
- `gitBranchToEnvironmentMapping` is planned in the `.infisical.json` schema, but not implemented.
- The Maven and Python injections mutate persisted run config objects (`MavenRunnerSettings`,
  `config.getEnvs()`, see section 6/README) — unlike Gradle/Spring Boot/Node, where only transient,
  never persisted objects are filled. The injected keys are removed again right after the process
  starts (`InjectedEnvVars`), so they are only present for a few moments; if the IDE saves the
  project in exactly that window, they could still end up in `.idea/workspace.xml` until the next
  save. As soon as `MavenExecutionConfiguratorProvider` (available from IDE 2026.1) can become the
  minimum requirement, Maven should be migrated to that.
- For Maven and Python run configs, the checkbox and the selection are currently **not** persisted
  (`InjectSecretsRunConfigurationsExtensionMaven`/`InjectSecretsRunConfigurationsExtensionPython`
  don't implement `readExternal`/`writeExternal` yet) — unlike Gradle/Spring Boot/JUnit/npm, the
  selection is lost on an IDE restart.
- `InjectSecretsRunConfigurationsExtensionNx` registers `isApplicableFor`/`createEditor` for the
  generic "Modify options" mechanism, but according to a code comment `NxCommandConfiguration`
  does not open this tab in practice — `patchCommandLine`/`updateJavaParameters` stay empty. Whether this
  class is therefore completely dead scaffolding or does take effect in some Nx Console versions is
  unverified (see README, section "Nx Console").
- There are **no automated tests** for the Nx injection (unlike Gradle/npm) —
  the behavior of `InjectSecretsBeforeRunTaskProviderNx`/`InjectSecretsRunConfigListenerNx` has
  only been traced through code review, not backed by unit tests or a documented
  sandbox smoke test.

## Open questions

- Is `InjectSecretsRunConfigurationsExtensionNx` (empty `patchCommandLine`/`updateJavaParameters`)
  dead scaffolding, or is it called after all under certain Nx Console versions/configurations?
  This could only be clarified by a targeted sandbox test with logging in both methods.
- Does the project/environment selection from `InjectSecretsBeforeRunTaskDialogNx`
  (`InjectSecretsBeforeRunTaskNx.readExternal`/`writeExternal`) persist reliably across IDE
  restarts? The mechanism looks like it, but is not backed by a test.
- Is `InjectSecretsRunConfigListenerNx.processStarted` always fast enough to remove the secrets from
  `NxRunSettings` before a user manually saves the run config between start and process end?
  Currently assumed purely by design, not verified by a race condition test.

Current state of open tasks: see [TODO.md](../TODO.md).
