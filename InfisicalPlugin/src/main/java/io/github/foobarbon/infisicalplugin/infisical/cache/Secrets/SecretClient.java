package io.github.foobarbon.infisicalplugin.infisical.cache.Secrets;

import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.ListProjects.ListProjectsResponse;
import io.github.foobarbon.infisicalplugin.infisical.http.HttpApiResponse;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import com.google.gson.Gson;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Pattern;


public class SecretClient {

    private static final String SECRETS_PATH = "/api/v4/secrets";
    private static final String PROJECTS_PATH = "/api/v1/projects";

    public static final String ROOT_SECRET_PATH = "/";
    // Infisical folder names: letters, digits, '-' and '_'; this also rules out ".." and the like.
    private static final Pattern SECRET_PATH = Pattern.compile("^/(?:[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*)?$");

    private final InfisicalHttpClient httpClient;
    private final Gson gson = new Gson();
    public SecretClient(InfisicalHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * Normalizes a folder path inside an Infisical environment: empty/null becomes "/",
     * a missing leading slash and extra trailing slashes are fixed.
     *
     * @throws IllegalArgumentException if the path contains invalid characters or segments (e.g. "..")
     */
    public static String normalizeSecretPath(String secretPath) {
        if (secretPath == null || secretPath.isBlank()) {
            return ROOT_SECRET_PATH;
        }
        String path = secretPath.trim();
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (!SECRET_PATH.matcher(path).matches()) {
            throw new IllegalArgumentException("Invalid secret path '" + secretPath
                    + "': use folder names with letters, digits, '-' or '_', e.g. /backend/api");
        }
        return path;
    }

    public SecretsAPICallResponse secrets(String projectID, String environment, String secretPath, String token) throws InfisicalHttpException
    {
        HttpApiResponse response = httpClient.send(
                "GET",
                SECRETS_PATH
                + "?projectId=" + projectID + "&environment=" + environment
                + "&secretPath=" + URLEncoder.encode(normalizeSecretPath(secretPath), StandardCharsets.UTF_8)
                + "&includePersonalOverrides=true",
                Map.of("Content-Type", "application/json","Authorization","Bearer " + token),
                null
        );
        return gson.fromJson(response.body(), SecretsAPICallResponse.class);
    }

    public ListProjectsResponse listProjects(String token) throws InfisicalHttpException
    {
        HttpApiResponse response = httpClient.send("GET", PROJECTS_PATH, Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token),
                null);
        return gson.fromJson(response.body(), ListProjectsResponse.class);
    }
}
