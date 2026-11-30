package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.node;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettingsEditor;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.javascript.nodejs.execution.AbstractNodeTargetRunProfile;
import com.intellij.javascript.nodejs.execution.NodeTargetRun;
import com.intellij.javascript.nodejs.execution.runConfiguration.AbstractNodeRunConfigurationExtension;
import com.intellij.javascript.nodejs.execution.runConfiguration.NodeRunConfigurationLaunchSession;
import com.intellij.openapi.options.SettingsEditor;
import org.jetbrains.annotations.NotNull;
import com.intellij.execution.configuration.EnvironmentVariablesData;
import org.jdom.Element;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;


/**
 * Hooks into the Node.js-specific extension point
 * {@code JavaScript.nodeRunConfigurationExtension} (Targets API) - NOT into the generic
 * {@code com.intellij.runConfigurationExtension}/{@code patchCommandLine}, which
 * npm/Node run configs do not call.
 */
public class InjectIntoNpmProcess extends AbstractNodeRunConfigurationExtension {
    @Override
    public boolean isApplicableFor(@NotNull AbstractNodeTargetRunProfile configuration) {
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <P extends AbstractNodeTargetRunProfile> SettingsEditor<P> createEditor(@NotNull P configuration) {
        return (SettingsEditor<P>) (SettingsEditor<?>) new InjectSecretsSettingsEditor();
    }

    @Override
    public String getEditorTitle() {
        return "Infisical";
    }

    @Override
    protected void readExternal(@NotNull AbstractNodeTargetRunProfile configuration, @NotNull Element element) {
        InjectSecretsSettings.readExternal(configuration, element);
    }

    @Override
    protected void writeExternal(@NotNull AbstractNodeTargetRunProfile configuration, @NotNull Element element) {
        InjectSecretsSettings.writeExternal(configuration, element);
    }

    @Override
    public NodeRunConfigurationLaunchSession createLaunchSession(
            @NotNull AbstractNodeTargetRunProfile configuration,
            @NotNull ExecutionEnvironment environment) throws ExecutionException {
        return new NodeRunConfigurationLaunchSession() {
            @Override
            public void addNodeOptionsTo(@NotNull NodeTargetRun targetRun) throws ExecutionException {
                InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(configuration);
                if (!settings.enabled) {
                    return; // Infisical not enabled for this run configuration
                }
                else if (!TokenManager.getInstance().isTokenValid()) {
                    ErrorNotifier.notifyNotLoggedIn(configuration.getProject(), configuration);
                    return;
                }

                Map<String, String> secrets;
                try {
                    secrets = Cache.getInstance().loadSecrets(targetRun.getProject(), settings.toSelection());
                } catch (IOException | InfisicalHttpException e) {
                    ErrorNotifier.notify(targetRun.getProject(), e);
                    return;
                }

                EnvironmentVariablesData data = configuration.getEnvData();
                Map<String,String> mutableMap = new HashMap<>(data.getEnvs());

                for(Map.Entry<String,String> environmentVar : secrets.entrySet())
                {
                    mutableMap.putIfAbsent(environmentVar.getKey(), environmentVar.getValue());
                }

                EnvironmentVariablesData merged = EnvironmentVariablesData.create(mutableMap,data.isPassParentEnvs());
                targetRun.setEnvData(merged);
            }
        };
    }
}
