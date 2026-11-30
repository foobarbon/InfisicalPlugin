package io.github.foobarbon.infisicalplugin.infisical.cache.Secrets;

import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Secrets in sub-folders of an environment: the path must be normalized/validated and sent to
 * Infisical with every secrets call - otherwise the API only returns "/".
 */
class SecretClientSecretPathTest {

    private HttpServer server;
    private SecretClient secretClient;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
        secretClient = new SecretClient(new InfisicalHttpClient("http://localhost:" + server.getAddress().getPort()));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "/", "//"})
    void normalize_emptyOrRoot_isRoot(String input) {
        assertEquals("/", SecretClient.normalizeSecretPath(input));
    }

    @ParameterizedTest
    @CsvSource({
            "backend, /backend",
            "/backend/, /backend",
            "' /backend/api ', /backend/api",
            "/iris-sync/my_app, /iris-sync/my_app",
    })
    void normalize_fixesSlashesAndWhitespace(String input, String expected) {
        assertEquals(expected, SecretClient.normalizeSecretPath(input));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/../other", "/a/../b", "/a//b", "/a b", "/a?x=1", "/a#b", "\\a", "/a/./b"})
    void normalize_rejectsInvalidPaths(String input) {
        assertThrows(IllegalArgumentException.class, () -> SecretClient.normalizeSecretPath(input));
    }

    @Test
    void secrets_sendsSecretPathAsQueryParameter() throws InfisicalHttpException {
        AtomicReference<String> query = new AtomicReference<>();
        server.createContext("/api/v4/secrets", exchange -> {
            query.set(exchange.getRequestURI().getQuery());
            respond(exchange, "{\"secrets\":[]}");
        });

        secretClient.secrets("proj-1", "dev", "backend/api/", "token");

        assertTrue(query.get().contains("secretPath=/backend/api"), query.get());
    }

    @Test
    void secrets_withoutPath_usesRoot() throws InfisicalHttpException {
        AtomicReference<String> query = new AtomicReference<>();
        server.createContext("/api/v4/secrets", exchange -> {
            query.set(exchange.getRequestURI().getQuery());
            respond(exchange, "{\"secrets\":[]}");
        });

        secretClient.secrets("proj-1", "dev", null, "token");

        assertTrue(query.get().contains("secretPath=/&"), query.get());
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
