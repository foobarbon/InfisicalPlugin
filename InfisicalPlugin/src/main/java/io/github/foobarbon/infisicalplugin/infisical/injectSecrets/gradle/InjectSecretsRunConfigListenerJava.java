package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle;

import com.intellij.execution.ExecutionListener;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.openapi.externalSystem.service.execution.ExternalSystemRunConfiguration;
import org.jetbrains.annotations.NotNull;

import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;

/**
 * Runs before a Gradle run configuration starts and puts its current Infisical selection on the
 * run configuration, from where IntelliJ carries it to {@link InjectIntoGradleProcess} (see
 * {@link GradleInjectionRegistry}). Refreshed on every start, so turning Infisical off in the run
 * configuration takes effect on the next run.
 */
public class InjectSecretsRunConfigListenerJava implements ExecutionListener {
    @Override
    public void processStartScheduled(@NotNull String executorId, @NotNull ExecutionEnvironment env) {
        if (!(env.getRunProfile() instanceof ExternalSystemRunConfiguration config)) {
            return;
        }

        InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(config);
        GradleInjectionRegistry.markRunConfiguration(config, settings.enabled ? settings.toSelection() : null);
    }
}
