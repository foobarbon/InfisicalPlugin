package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.cache.SecretSelection;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.plugins.gradle.service.execution.GradleExecutionContext;
import org.jetbrains.plugins.gradle.service.project.GradleExecutionHelperExtension;
import org.jetbrains.plugins.gradle.settings.GradleExecutionSettings;

import java.io.IOException;
import java.util.Map;

/**
 * Hooks into the extension point {@code org.jetbrains.plugins.gradle.executionHelperExtension}.
 * <p>
 * {@link #configureSettings} is called for every Gradle execution, before the
 * {@code settings.getEnv()} map is copied into the Gradle Tooling API operation (method
 * {@code setupEnvironment} in {@code GradleExecutionHelper}). The settings object is created per
 * execution, so the secrets reach the Gradle process but are never shown in or saved with the run
 * configuration.
 * <p>
 * Only task executions that belong to an Infisical-enabled run are injected (see
 * {@link GradleInjectionRegistry}); project sync and every other Gradle execution are left alone.
 */
public class InjectIntoGradleProcess implements GradleExecutionHelperExtension {
    @Override
    public void configureSettings(@NotNull GradleExecutionSettings settings, @NotNull GradleExecutionContext context) {
        if (context.getTaskId().getType() != ExternalSystemTaskType.EXECUTE_TASK) {
            return; // project sync / task list refresh, never injected
        }

        SecretSelection selection = GradleInjectionRegistry.selectionOf(settings);
        if (selection == null) {
            selection = GradleInjectionRegistry.takeDelegatedRun(context.getProject());
        }
        if (selection == null) {
            return; // not started by an Infisical-enabled run
        }

        if (!TokenManager.getInstance().isTokenValid()) {
            ErrorNotifier.notifyNotLoggedIn(context.getProject(), null);
            return;
        }

        Map<String, String> secrets;
        try {
            secrets = Cache.getInstance().loadSecrets(context.getProject(), selection);
        } catch (IOException | InfisicalHttpException e) {
            ErrorNotifier.notify(context.getProject(), e);
            return;
        }

        for (Map.Entry<String, String> secret : secrets.entrySet()) {
            if (!settings.getEnv().containsKey(secret.getKey())) {
                settings.addEnvironmentVariable(secret.getKey(), secret.getValue());
            }
        }
    }
}
