# To-do list

## Infisical integration

- [ ] #1 Clean, transient Maven secret injection: once the plugin's minimum IDE version can be raised to 2026.1+, move `InjectSecretsRunConfigListenerMaven` to the extension point `MavenExecutionConfiguratorProvider` (`org.jetbrains.idea.maven.runner.executionConfigurator`), which provides a transient env map instead of the persisted `MavenRunnerSettings`. Then secrets never touch the saved run config, and the inject-and-remove workaround (`InjectedEnvVars`) plus its remaining risks (IDE saving in the short window around the start, two parallel runs of the same config) go away for Maven. Verify with `javap` that the EP really exists in the bundled `maven.jar` of the new minimum version. Also check whether Python has a comparable transient hook, since it uses the same workaround.

- [ ] #3 Replace `SimpleListCellRenderer.create(Customizer)` in `SecretPathComboBox`: the plugin verifier reports it as scheduled for removal from 2026.2 on. It still works in 2026.3; switch to a replacement that also exists in 2025.3, or raise the minimum IDE version first.

## Documentation

- [ ] #2 Add screenshots to README.
