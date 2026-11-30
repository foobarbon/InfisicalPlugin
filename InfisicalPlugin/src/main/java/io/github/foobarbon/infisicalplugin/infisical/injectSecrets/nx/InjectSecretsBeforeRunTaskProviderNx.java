package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.nx;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.cache.SecretSelection;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectedEnvVars;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import com.intellij.execution.BeforeRunTaskProvider;
import com.intellij.execution.configuration.EnvironmentVariablesData;
import com.intellij.execution.configurations.RunConfiguration;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.util.Key;
import dev.nx.console.run.NxCommandConfiguration;
import dev.nx.console.run.NxRunSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.concurrency.Promise;
import org.jetbrains.concurrency.Promises;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class InjectSecretsBeforeRunTaskProviderNx extends BeforeRunTaskProvider<InjectSecretsBeforeRunTaskNx> {

    public static final Key<InjectSecretsBeforeRunTaskNx> ID = Key.create("Infisical.InjectSecrets.Nx");

    @Override
    public Key<InjectSecretsBeforeRunTaskNx> getId() {
        return ID;
    }

    @Override
    public String getName() {
        return "Infisical: Inject secrets";
    }

    @Override
    public @Nullable InjectSecretsBeforeRunTaskNx createTask(@NotNull RunConfiguration runConfiguration) {
        if (!(runConfiguration instanceof NxCommandConfiguration)) {
            return null;
        }
        return new InjectSecretsBeforeRunTaskNx(ID);
    }

    @Override
    public boolean isConfigurable() {
        return true;
    }

    @Override
    public Promise<Boolean> configureTask(@NotNull DataContext context,
                                           @NotNull RunConfiguration configuration,
                                           @NotNull InjectSecretsBeforeRunTaskNx task) {
        InjectSecretsBeforeRunTaskDialogNx dialog = new InjectSecretsBeforeRunTaskDialogNx(
                configuration.getProject(), task.project, task.environment, task.secretPath);

        boolean confirmed = dialog.showAndGet();
        if (confirmed) {
            task.project = dialog.getSelectedProject();
            task.projectId = dialog.getSelectedProjectId();
            task.environment = dialog.getSelectedEnvironment();
            task.secretPath = dialog.getSelectedSecretPath();
        }
        return Promises.resolvedPromise(confirmed);
    }

    /**
     * Loads the secrets of the task's selection and adds them to the Nx run settings for this
     * start; {@link InjectSecretsRunConfigListenerNx} removes exactly the added entries again once
     * the process has started (see {@link InjectedEnvVars}).
     */
    @Override
    public boolean executeTask(@NotNull DataContext context, @NotNull RunConfiguration configuration,
                                @NotNull ExecutionEnvironment env, @NotNull InjectSecretsBeforeRunTaskNx task) {
        NxCommandConfiguration config = (NxCommandConfiguration) configuration;
        NxRunSettings currentSettings = config.getNxRunSettings();

        Map<String, String> secrets;
        try {
            secrets = Cache.getInstance().loadSecrets(configuration.getProject(),
                    new SecretSelection(task.projectId, task.environment, task.secretPath));
        } catch (IOException | InfisicalHttpException e) {
            ErrorNotifier.notify(configuration.getProject(), e);
            return true; // start without secrets, like every other run type
        }

        EnvironmentVariablesData environmentVariablesData = currentSettings.getEnvironmentVariables();
        Map<String, String> added = new HashMap<>();
        Map<String, String> merged = InjectedEnvVars.merge(environmentVariablesData.getEnvs(), secrets, added);
        currentSettings.setEnvironmentVariables(
                EnvironmentVariablesData.create(merged, environmentVariablesData.isPassParentEnvs()));
        InjectedEnvVars.remember(env, added);

        return true;
    }
}
