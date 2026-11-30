package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.nx;

import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectedEnvVars;
import com.intellij.execution.ExecutionListener;
import com.intellij.execution.configuration.EnvironmentVariablesData;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.runners.ExecutionEnvironment;
import dev.nx.console.run.NxCommandConfiguration;
import dev.nx.console.run.NxRunSettings;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Removes the secrets that {@link InjectSecretsBeforeRunTaskProviderNx} added to the (persisted)
 * Nx run settings, once the process has started or failed to start. Only the entries this run
 * added are removed, so the user's own env vars with the same name stay untouched.
 */
public class InjectSecretsRunConfigListenerNx implements ExecutionListener {
    @Override
    public void processStarted(@NotNull String executorId, @NotNull ExecutionEnvironment env, @NotNull ProcessHandler handler) {
        removeInjectedSecrets(env);
    }

    @Override
    public void processNotStarted(@NotNull String executorId, @NotNull ExecutionEnvironment env) {
        removeInjectedSecrets(env);
    }

    private static void removeInjectedSecrets(ExecutionEnvironment env) {
        if (!(env.getRunProfile() instanceof NxCommandConfiguration config)) {
            return;
        }
        Map<String, String> added = InjectedEnvVars.takeRemembered(env);
        if (added == null) {
            return;
        }

        NxRunSettings settings = config.getNxRunSettings();
        EnvironmentVariablesData current = settings.getEnvironmentVariables();
        settings.setEnvironmentVariables(EnvironmentVariablesData.create(
                InjectedEnvVars.withoutInjected(current.getEnvs(), added), current.isPassParentEnvs()));
        config.setNxRunSettings(settings);
    }
}
