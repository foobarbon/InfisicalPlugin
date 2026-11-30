package io.github.foobarbon.infisicalplugin.infisical.injectSecrets;

import io.github.foobarbon.infisicalplugin.infisical.cache.SecretSelection;

import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.openapi.util.Key;

import org.jdom.Element;
import org.jetbrains.annotations.NotNull;

public class InjectSecretsSettings {

    public static final Key<InjectSecretsSettings> KEY =
            Key.create("io.github.foobarbon.infisicalplugin.InjectSecretsSettings");

    private static final String ELEMENT_NAME = "InfisicalSecretsInjection";
    private static final String ATTR_ENABLED = "enabled";
    private static final String ATTR_ENVIRONMENT = "environment";
    private static final String ATTR_PROJECT = "project";
    private static final String ATTR_PROJECT_ID = "projectId";
    private static final String ATTR_SECRET_PATH = "secretPath";

    public boolean enabled = false;
    public String selectedEnvironment = null;
    public String selectedProject = null;
    public String selectedProjectId = null;
    /** Folder inside the environment that secrets are loaded from; null = root "/". */
    public String selectedSecretPath = null;

    /** The project/environment/folder this run configuration loads secrets from. */
    public SecretSelection toSelection() {
        return new SecretSelection(selectedProjectId, selectedEnvironment, selectedSecretPath);
    }

    public static InjectSecretsSettings getOrCreate(@NotNull RunConfigurationBase<?> config) {
        InjectSecretsSettings settings = config.getCopyableUserData(KEY);
        if (settings == null) {
            settings = new InjectSecretsSettings();
            config.putCopyableUserData(KEY, settings);
        }
        return settings;
    }

    /**
     * Shared persistence logic for all RunConfigurationExtensions that can inject Infisical
     * secrets (Gradle, npm/Node, ...) - avoids duplicate readExternal/writeExternal
     * implementations per extension.
     */
    public static void readExternal(@NotNull RunConfigurationBase<?> configuration, @NotNull Element element) {
        Element child = element.getChild(ELEMENT_NAME);
        InjectSecretsSettings settings = getOrCreate(configuration);
        settings.enabled = child != null && Boolean.parseBoolean(child.getAttributeValue(ATTR_ENABLED, "true"));
        settings.selectedEnvironment = child != null
                ? child.getAttributeValue(ATTR_ENVIRONMENT, (String) null)
                : null;
        settings.selectedProject = child != null
                ? child.getAttributeValue(ATTR_PROJECT, (String) null)
                : null;
        settings.selectedProjectId = child != null
                ? child.getAttributeValue(ATTR_PROJECT_ID, (String) null)
                : null;
        settings.selectedSecretPath = child != null
                ? child.getAttributeValue(ATTR_SECRET_PATH, (String) null)
                : null;
    }

    public static void writeExternal(@NotNull RunConfigurationBase<?> configuration, @NotNull Element element) {
        InjectSecretsSettings settings = getOrCreate(configuration);
        Element child = new Element(ELEMENT_NAME);
        child.setAttribute(ATTR_ENABLED, String.valueOf(settings.enabled));
        if (settings.selectedEnvironment != null) {
            child.setAttribute(ATTR_ENVIRONMENT, settings.selectedEnvironment);
        }
        if (settings.selectedProject != null) {
            child.setAttribute(ATTR_PROJECT, settings.selectedProject);
        }
        if (settings.selectedProjectId != null) {
            child.setAttribute(ATTR_PROJECT_ID, settings.selectedProjectId);
        }
        if (settings.selectedSecretPath != null) {
            child.setAttribute(ATTR_SECRET_PATH, settings.selectedSecretPath);
        }
        element.addContent(child);
    }
}
