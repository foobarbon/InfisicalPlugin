package io.github.foobarbon.infisicalplugin.infisical.cache;

import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.*;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import io.github.foobarbon.infisicalplugin.infisical.settings.InfisicalAppSettings;
import com.google.common.reflect.TypeToken;
import com.google.gson.Gson;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import java.util.*;

public class Cache {
    private static final Cache INSTANCE = new Cache();
    private final Map<String,String> secrets = new HashMap<>();

    private String environment = "";

    public static final String INFISICAL_JSON = ".infisical.json"; // publicly known file name, not a security risk

    private Cache(){}

    public static Cache getInstance()
    {
        return INSTANCE;
    }

    public String getCurrentEnviroment()
    {
        return environment;
    }

    /**
     * Fetches the secrets for one run from Infisical and applies the local overrides from
     * .infisical.local.json. The selection of the run configuration wins; .infisical.json only
     * provides defaults for a missing project/environment.
     *
     * @return a new map owned by the caller (later runs don't change it)
     * @throws MissingSelectionException if neither the selection nor .infisical.json names a
     *                                   project and environment
     */
    public synchronized Map<String,String> loadSecrets(Project project, SecretSelection selection) throws IOException, InfisicalHttpException {
        Map<String,String> defaults = readInfisicalJsonDefaults(project);
        String projectID = selection.projectId() != null ? selection.projectId() : defaults.get("workspaceId");
        String newEnvironment = selection.environment() != null ? selection.environment() : defaults.get("defaultEnvironment");
        if (projectID == null || projectID.isBlank() || newEnvironment == null || newEnvironment.isBlank()) {
            throw new MissingSelectionException("No Infisical project/environment selected. "
                    + "Select one in the Infisical settings of the run configuration.");
        }
        SecretClient secretClient= new SecretClient(new InfisicalHttpClient(resolveBaseUrl()));
        String token = TokenManager.getInstance().getTokenFromKeypass();
        applyEnvironment(projectID, newEnvironment, selection.secretPath(), token, secretClient);
        applyLocalEnvironment(project);
        return new HashMap<>(secrets);
    }

    void applyEnvironment(String projectID, String newEnvironment, String secretPath, String token, SecretClient secretClient) throws InfisicalHttpException {
        environment = newEnvironment;
        secrets.clear();

        SecretsAPICallResponse response = secretClient.secrets(projectID, newEnvironment, secretPath, token);

        for (SecretEntry entry : response.secrets()) {
            secrets.put(entry.secretKey(), entry.secretValue());
        }
    }

    public void applyLocalEnvironment(Project project) throws IOException {
        Path localInfisicalJson = Paths.get(Objects.requireNonNull(project.getBasePath()),".infisical.local.json");
        if (!Files.exists(localInfisicalJson)) {
            return;
        }

        Map<String, String> localOverrides = readConfig(project, ".infisical.local.json");
        if (localOverrides == null) {
            localOverrides = new HashMap<>();
        }

        applyOverrides(localOverrides);
    }

    private void applyOverrides(Map<String, String> overrides) {
        overrides.forEach((key, value) -> {
            if (value != null && !value.isBlank()) {
                secrets.put(key, value);
            }
        });
    }

    public static Map<String,String> readConfig(Project project,String jsonPath) throws IOException
    {
        Path configPath = Paths.get(Objects.requireNonNull(project.getBasePath()),jsonPath);
        String JSON = Files.readString(configPath);
        return new Gson().fromJson(JSON,new TypeToken<Map<String, String>>(){}.getType());
    }

    /**
     * Returns the Infisical instance to use, from the IDE-wide settings
     * ({@link InfisicalAppSettings}, Settings &gt; Tools &gt; Infisical). Deliberately not overridable via
     * ".infisical.json"/".infisical.local.json", so that a repository cannot redirect the token.
     * Without a running Application (plain unit tests) {@link InfisicalHttpClient#DEFAULT_BASE_URL}.
     */
    public static String resolveBaseUrl() {
        if (ApplicationManager.getApplication() == null) {
            return InfisicalHttpClient.DEFAULT_BASE_URL;
        }
        return InfisicalAppSettings.getInstance().getBaseUrl();
    }

    /**
     * Reads the optional .infisical.json (created e.g. by "infisical init" and shared with the
     * Infisical CLI). The plugin never writes it; it only uses "workspaceId"/"defaultEnvironment" as
     * defaults when a run configuration has no selection of its own. Returns an empty map if the
     * file does not exist or is empty.
     *
     * @throws IOException if the file exists but cannot be read or parsed
     */
    public static Map<String,String> readInfisicalJsonDefaults(Project project) throws IOException
    {
        if (!getInstance().infisicalJsonExists(project)) {
            return Map.of();
        }
        Map<String,String> values = readConfig(project, INFISICAL_JSON);
        return values != null ? values : Map.of();
    }

    public Map<String,String> getSecrets()
    {
        return secrets;
    }

    public void clearCache()
    {
        environment = "";
        Cache.getInstance().getSecrets().clear();
    }

    public boolean infisicalJsonExists(Project project)
    {
        return Files.exists(Paths.get(Objects.requireNonNull(project.getBasePath()), ".infisical.json"));
    }
}
