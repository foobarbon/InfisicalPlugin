package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.springboot;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsOptionsGroup;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettingsEditor;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle.GradleInjectionRegistry;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle.InjectSecretsRunConfigurationExtension;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.RunConfigurationExtension;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.configurations.JavaParameters;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.configurations.RunnerSettings;

import com.intellij.openapi.options.SettingsEditor;

import org.jdom.Element;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Counterpart of {@link InjectSecretsRunConfigurationExtension}, only for Spring Boot run configs -
 * kept separate because com.intellij.spring.boot is a separate optional plugin that is not
 * present in every Java-capable IDE (see withSpringBoot.xml).
 */
public class InjectSecretsRunConfigurationExtensionSpringBoot extends RunConfigurationExtension {

    @Override
    public boolean isApplicableFor(@NotNull RunConfigurationBase<?> configuration) {
        return SpringBootRunConfigurationSupport.isSpringBootRunConfiguration(configuration);
    }

    @Override
    public boolean isEnabledFor(@NotNull RunConfigurationBase applicableConfiguration, RunnerSettings runnerSettings) {
        return InjectSecretsSettings.getOrCreate(applicableConfiguration).enabled;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected <P extends RunConfigurationBase<?>> SettingsEditor<P> createEditor(@NotNull P configuration) {
        return (SettingsEditor<P>) new InjectSecretsSettingsEditor();
    }

    @Override
    protected String getEditorTitle() {
        return "Infisical";
    }

    @Override
    protected <P extends RunConfigurationBase<?>> List<SettingsEditor<P>> createFragments(@NotNull P configuration) {
        return InjectSecretsOptionsGroup.fragment(getSerializationId(), getEditorTitle(),
                createEditor(configuration), config -> isEnabledFor(config, null));
    }

    @Override
    protected void readExternal(@NotNull RunConfigurationBase<?> configuration, @NotNull Element element) {
        InjectSecretsSettings.readExternal(configuration, element);
    }

    @Override
    protected void writeExternal(@NotNull RunConfigurationBase<?> configuration, @NotNull Element element) {
        InjectSecretsSettings.writeExternal(configuration, element);
    }

    @Override
    protected void patchCommandLine(@NotNull RunConfigurationBase configuration,
                                     RunnerSettings runnerSettings,
                                     @NotNull GeneralCommandLine cmdLine,
                                     @NotNull String runnerId) throws ExecutionException {

    }

    @Override
    public <T extends RunConfigurationBase<?>> void updateJavaParameters(T configuration,
                                                                          JavaParameters javaParameters,
                                                                          RunnerSettings runnerSettings) throws ExecutionException {
        // Runs natively, not through Gradle: drop the hand-off the listener registered for that case.
        GradleInjectionRegistry.takeDelegatedRun(configuration.getProject());

        if (!TokenManager.getInstance().isTokenValid()) {
            ErrorNotifier.notifyNotLoggedIn(configuration.getProject(), configuration);
            return;
        }

        Map<String, String> secrets;
        try {
            secrets = Cache.getInstance().loadSecrets(configuration.getProject(),
                    InjectSecretsSettings.getOrCreate(configuration).toSelection());
        } catch (IOException | InfisicalHttpException e) {
            ErrorNotifier.notify(configuration.getProject(), e);
            return;
        }

        for(Map.Entry<String,String> environmentVar : secrets.entrySet())
        {
            javaParameters.getEnv().putIfAbsent(environmentVar.getKey(), environmentVar.getValue());
        }
    }
}
