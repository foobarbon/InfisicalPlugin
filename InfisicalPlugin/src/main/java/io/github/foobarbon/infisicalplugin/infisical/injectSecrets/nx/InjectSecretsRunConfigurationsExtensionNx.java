package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.nx;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettingsEditor;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.openapi.options.SettingsEditor;
import dev.nx.console.run.NxCommandConfiguration;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.RunConfigurationExtension;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.configurations.JavaParameters;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.configurations.RunnerSettings;
import com.intellij.openapi.externalSystem.service.execution.ExternalSystemRunConfiguration;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.util.Map;

public class InjectSecretsRunConfigurationsExtensionNx extends RunConfigurationExtension {
    @Override
    public <T extends RunConfigurationBase<?>> void updateJavaParameters(@NonNull T t, @NotNull JavaParameters javaParameters, @Nullable RunnerSettings runnerSettings) throws ExecutionException {

    }

    /**
     * Hypothesis: NxCommandConfiguration starts its process through a GeneralCommandLine-based
     * CommandLineState, so the platform calls this method automatically before the process starts
     * (as e.g. for simple Application/External Tool run configs). Whether this is really the case
     * for Nx Console cannot be verified without a test, since the plugin's source is not available -
     * if nothing arrives here, Nx needs its own extension point like Gradle
     * ({@link io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle.InjectIntoGradleProcess})
     * or Node ({@link io.github.foobarbon.infisicalplugin.infisical.injectSecrets.node.InjectIntoNpmProcess}).
     */
    @Override
    protected void patchCommandLine(@NotNull RunConfigurationBase configuration,
                                     RunnerSettings runnerSettings,
                                     @NotNull GeneralCommandLine cmdLine,
                                     @NotNull String runnerId) throws ExecutionException {
    }

    @Override
    public boolean isApplicableFor(@NonNull RunConfigurationBase<?> runConfigurationBase) {
        return runConfigurationBase instanceof NxCommandConfiguration;
    }

    @Override
    protected String getEditorTitle() {
        return "Infisical";
    }

    @Override
    @SuppressWarnings("unchecked")
    protected <P extends RunConfigurationBase<?>> SettingsEditor<P> createEditor(@NotNull P configuration) {
        return (SettingsEditor<P>) new InjectSecretsSettingsEditor();
    }

    @Override
    protected void readExternal(@NotNull RunConfigurationBase<?> configuration, @NotNull Element element) {
        InjectSecretsSettings.readExternal(configuration, element);
    }

    @Override
    protected void writeExternal(@NotNull RunConfigurationBase<?> configuration, @NotNull Element element) {
        InjectSecretsSettings.writeExternal(configuration, element);
    }
}