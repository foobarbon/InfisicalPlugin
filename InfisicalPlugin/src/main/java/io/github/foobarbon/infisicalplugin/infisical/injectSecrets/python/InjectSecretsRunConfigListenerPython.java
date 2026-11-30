package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.python;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectedEnvVars;
import com.intellij.execution.ExecutionListener;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.runners.ExecutionEnvironment;
import org.jetbrains.annotations.NotNull;

import com.jetbrains.python.run.AbstractPythonRunConfiguration;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * config.getEnvs() is part of the persisted run configuration, so the secrets are only added for
 * the start and removed again right after it (see {@link InjectedEnvVars}).
 */
public class InjectSecretsRunConfigListenerPython implements ExecutionListener {
    @Override
    public void processStartScheduled(@NotNull String executorId, @NotNull ExecutionEnvironment env) {
        if (!(env.getRunProfile() instanceof AbstractPythonRunConfiguration<?> config)) {
            return;
        }

        InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(config);
        if(!settings.enabled)
        {
            return;
        }

        Map<String, String> secrets;
        try {
            secrets = Cache.getInstance().loadSecrets(config.getProject(), settings.toSelection());
        } catch (IOException | InfisicalHttpException e) {
            ErrorNotifier.notify(config.getProject(), e);
            return;
        }

        Map<String, String> added = new HashMap<>();
        config.setEnvs(InjectedEnvVars.merge(config.getEnvs(), secrets, added));
        InjectedEnvVars.remember(env, added);
    }

    @Override
    public void processStarted(@NotNull String executorId, @NotNull ExecutionEnvironment env, @NotNull ProcessHandler handler) {
        removeInjectedSecrets(env);
    }

    @Override
    public void processNotStarted(@NotNull String executorId, @NotNull ExecutionEnvironment env) {
        removeInjectedSecrets(env);
    }

    private static void removeInjectedSecrets(ExecutionEnvironment env) {
        if (!(env.getRunProfile() instanceof AbstractPythonRunConfiguration<?> config)) {
            return;
        }
        Map<String, String> added = InjectedEnvVars.takeRemembered(env);
        if (added != null) {
            config.setEnvs(InjectedEnvVars.withoutInjected(config.getEnvs(), added));
        }
    }
}
