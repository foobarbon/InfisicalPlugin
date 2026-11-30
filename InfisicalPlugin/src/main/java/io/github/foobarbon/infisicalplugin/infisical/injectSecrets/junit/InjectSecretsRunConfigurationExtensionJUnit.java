package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.junit;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsOptionsGroup;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettingsEditor;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.RunConfigurationExtension;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.configurations.JavaParameters;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.configurations.RunnerSettings;
import com.intellij.execution.junit.JUnitConfiguration;
import com.intellij.openapi.options.SettingsEditor;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Injects Infisical secrets into JUnit run configurations (tests run by IntelliJ itself; tests run
 * via "Run tests using: Gradle" are Gradle configs and covered by InjectIntoGradleProcess).
 * <p>
 * JUnit builds a fresh {@link JavaParameters} for every run and calls updateJavaParameters()
 * through JavaRunConfigurationExtensionManager (JavaTestFrameworkRunnableState.createJavaParameters,
 * verified via javap against 2025.3.5), only if isEnabledFor() is true. The secrets therefore only
 * reach the started process and are never saved with the run configuration.
 */
public class InjectSecretsRunConfigurationExtensionJUnit extends RunConfigurationExtension {

    @Override
    public boolean isApplicableFor(@NotNull RunConfigurationBase<?> configuration) {
        return configuration instanceof JUnitConfiguration;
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
        if (!TokenManager.getInstance().isTokenValid()) {
            ErrorNotifier.notifyNotLoggedIn(configuration.getProject(), configuration);
            return;
        }

        // The configuration is available right here, so no ExecutionListener relay is needed.
        InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(configuration);
        Map<String, String> secrets;
        try {
            secrets = Cache.getInstance().loadSecrets(configuration.getProject(), settings.toSelection());
        } catch (IOException | InfisicalHttpException e) {
            ErrorNotifier.notify(configuration.getProject(), e);
            return;
        }

        for (Map.Entry<String, String> secret : secrets.entrySet()) {
            javaParameters.getEnv().putIfAbsent(secret.getKey(), secret.getValue());
        }
    }
}
