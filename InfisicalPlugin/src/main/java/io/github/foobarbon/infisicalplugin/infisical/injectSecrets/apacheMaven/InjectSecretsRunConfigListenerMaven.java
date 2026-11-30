package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.apacheMaven;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectedEnvVars;
import com.intellij.execution.ExecutionListener;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.runners.ExecutionEnvironment;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.idea.maven.execution.MavenRunConfiguration;
import org.jetbrains.idea.maven.execution.MavenRunnerSettings;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * MavenRunnerSettings is part of the persisted run configuration, so the secrets are only added for
 * the start and removed again right after it (see {@link InjectedEnvVars}). The user's own
 * environment variables are kept; on a name clash their value wins.
 */
public class InjectSecretsRunConfigListenerMaven implements ExecutionListener  {
    @Override
    public void processStartScheduled(@NotNull String executorId, @NotNull ExecutionEnvironment env) {
        if (!(env.getRunProfile() instanceof MavenRunConfiguration config)) {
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

        MavenRunnerSettings mavenRunnerSettings = config.getRunnerSettings();
        if (mavenRunnerSettings == null) {
            mavenRunnerSettings = new MavenRunnerSettings();
            config.setRunnerSettings(mavenRunnerSettings);
        }

        try {
            Map<String, String> added = new HashMap<>();
            mavenRunnerSettings.setEnvironmentProperties(InjectedEnvVars.merge(
                    mavenRunnerSettings.getEnvironmentProperties(), secrets, added));
            InjectedEnvVars.remember(env, added);
        }
        catch(Throwable t)
        {
            ErrorNotifier.notify(config.getProject(),
                    "Infisical: secret injection for Maven failed (" + t.getClass().getSimpleName() + ": " + t.getMessage() + "). The Maven run configuration may have been changed by a newer IntelliJ version.");
        }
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
        if (!(env.getRunProfile() instanceof MavenRunConfiguration config)) {
            return;
        }
        Map<String, String> added = InjectedEnvVars.takeRemembered(env);
        MavenRunnerSettings mavenRunnerSettings = config.getRunnerSettings();
        if (added != null && mavenRunnerSettings != null) {
            mavenRunnerSettings.setEnvironmentProperties(
                    InjectedEnvVars.withoutInjected(mavenRunnerSettings.getEnvironmentProperties(), added));
        }
    }
}
