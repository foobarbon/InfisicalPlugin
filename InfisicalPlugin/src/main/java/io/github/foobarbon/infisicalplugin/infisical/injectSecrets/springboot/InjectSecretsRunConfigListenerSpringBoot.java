package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.springboot;

import com.intellij.execution.ExecutionListener;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.runners.ExecutionEnvironment;

import org.jetbrains.annotations.NotNull;

import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle.GradleInjectionRegistry;

/**
 * Covers Spring Boot run configurations set to "Run using: Gradle". IntelliJ runs those through a
 * generated Gradle run configuration that doesn't carry the Infisical settings, so the selection
 * is handed over to the next Gradle task execution of this IDE project (see
 * {@link GradleInjectionRegistry}). The native Spring Boot path doesn't need this:
 * {@link InjectSecretsRunConfigurationExtensionSpringBoot#updateJavaParameters} reads the settings
 * itself and discards the hand-off.
 * <p>
 * Kept separate from the Gradle listener because com.intellij.spring.boot is an optional plugin
 * that is not present in every Java-capable IDE (see withSpringBoot.xml).
 */
public class InjectSecretsRunConfigListenerSpringBoot implements ExecutionListener {
    @Override
    public void processStartScheduled(@NotNull String executorId, @NotNull ExecutionEnvironment env) {
        if (!(env.getRunProfile() instanceof RunConfigurationBase<?> config)
                || !SpringBootRunConfigurationSupport.isSpringBootRunConfiguration(config)) {
            return;
        }

        InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(config);
        if (settings.enabled) {
            GradleInjectionRegistry.registerDelegatedRun(env, config.getProject(), settings.toSelection());
        }
    }
}
