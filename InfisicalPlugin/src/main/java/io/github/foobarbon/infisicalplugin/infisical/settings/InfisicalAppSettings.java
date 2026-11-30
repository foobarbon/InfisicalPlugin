package io.github.foobarbon.infisicalplugin.infisical.settings;

import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * IDE-wide setting for the Infisical instance (e.g. self-hosted). Deliberately application-level and
 * not per project: a file inside the repository (formerly ".infisical.json" with "domain") must not be
 * able to redirect the token to a foreign server.
 */
@Service(Service.Level.APP)
@State(name = "InfisicalAppSettings", storages = @Storage("infisicalPlugin.xml"))
public final class InfisicalAppSettings implements PersistentStateComponent<InfisicalAppSettings.State> {

    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]", "::1");

    public static class State {
        public String baseUrl = InfisicalHttpClient.DEFAULT_BASE_URL;
    }

    private State state = new State();

    public static InfisicalAppSettings getInstance() {
        return ApplicationManager.getApplication().getService(InfisicalAppSettings.class);
    }

    @Override
    public @NotNull State getState() {
        return state;
    }

    @Override
    public void loadState(@NotNull State loaded) {
        state = loaded;
    }

    /**
     * Returns the saved URL; if the value in the XML is broken/tampered with, it falls back to
     * {@link InfisicalHttpClient#DEFAULT_BASE_URL}.
     */
    public String getBaseUrl() {
        try {
            return normalizeBaseUrl(state.baseUrl);
        } catch (IllegalArgumentException e) {
            return InfisicalHttpClient.DEFAULT_BASE_URL;
        }
    }

    public void setBaseUrl(String baseUrl) {
        state.baseUrl = normalizeBaseUrl(baseUrl);
    }

    /**
     * Validates and normalizes an instance URL: https only (http only for localhost, e.g. a local
     * Docker setup), host required, no query/fragment/user info, no trailing slash.
     *
     * @throws IllegalArgumentException with a user-readable message if the URL is invalid
     */
    public static String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("URL must not be empty.");
        }
        URI uri;
        try {
            uri = new URI(raw.trim());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Not a valid URL: " + e.getReason());
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        if (host == null || host.isEmpty()) {
            throw new IllegalArgumentException("URL must contain a host, e.g. https://infisical.example.com");
        }
        host = host.toLowerCase(Locale.ROOT);
        if (!scheme.equals("https") && !(scheme.equals("http") && LOOPBACK_HOSTS.contains(host))) {
            throw new IllegalArgumentException("URL must use https (http is only allowed for localhost).");
        }
        if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("URL must not contain credentials, a query or a fragment.");
        }

        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
        return scheme + "://" + host + port + path;
    }
}
