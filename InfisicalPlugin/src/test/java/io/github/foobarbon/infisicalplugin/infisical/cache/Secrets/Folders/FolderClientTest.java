package io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.Folders;

import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Path dropdown lists all folders of an environment, walked level by level. */
class FolderClientTest {

    private HttpServer server;
    private FolderClient folderClient;
    private final List<String> requestedQueries = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
        folderClient = new FolderClient(new InfisicalHttpClient("http://localhost:" + server.getAddress().getPort()));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void listAllPaths_returnsWholeTreeInOrder() throws InfisicalHttpException {
        stubFolders("/api/v2/folders", Map.of(
                "/", List.of("frontend", "backend"),
                "/backend", List.of("api", "db"),
                "/backend/api", List.of("v1")));

        List<String> paths = folderClient.listAllPaths("proj-1", "dev", "token");

        assertEquals(List.of("/", "/backend", "/backend/api", "/backend/api/v1", "/backend/db", "/frontend"), paths);
        assertTrue(requestedQueries.get(0).contains("projectId=proj-1"), requestedQueries.get(0));
        assertTrue(requestedQueries.get(0).contains("environment=dev"), requestedQueries.get(0));
    }

    @Test
    void listFolderNames_fallsBackToV1OnOlderServers() throws InfisicalHttpException {
        server.createContext("/api/v2/folders", exchange -> respond(exchange, 404, "{\"message\":\"Not Found\"}"));
        stubFolders("/api/v1/folders", Map.of("/", List.of("backend")));

        assertEquals(List.of("backend"), folderClient.listFolderNames("proj-1", "dev", "/", "token"));
        assertTrue(requestedQueries.get(0).contains("workspaceId=proj-1"), requestedQueries.get(0));
    }

    @Test
    void listFolderNames_otherErrorsAreNotHidden() {
        server.createContext("/api/v2/folders", exchange -> respond(exchange, 403, "{}"));

        InfisicalHttpException e = assertThrows(InfisicalHttpException.class,
                () -> folderClient.listFolderNames("proj-1", "dev", "/", "token"));
        assertEquals(403, e.getStatusCode());
    }

    @Test
    void listAllPaths_skipsFolderNamesThatAreNoValidPath() throws InfisicalHttpException {
        stubFolders("/api/v2/folders", Map.of("/", List.of("ok", "with space")));

        assertEquals(List.of("/", "/ok"), folderClient.listAllPaths("proj-1", "dev", "token"));
    }

    @Test
    void listAllPaths_stopsAtTheFolderLimit() throws InfisicalHttpException {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < FolderClient.MAX_FOLDERS + 50; i++) {
            many.add("f" + i);
        }
        stubFolders("/api/v2/folders", Map.of("/", many));

        assertEquals(FolderClient.MAX_FOLDERS, folderClient.listAllPaths("proj-1", "dev", "token").size());
    }

    /** Answers each request with the sub-folders of its "path" query parameter. */
    private void stubFolders(String endpoint, Map<String, List<String>> childrenByPath) {
        server.createContext(endpoint, exchange -> {
            String query = exchange.getRequestURI().getQuery();
            requestedQueries.add(query);
            List<String> children = childrenByPath.getOrDefault(parseQuery(query).get("path"), List.of());
            String json = children.stream()
                    .map(name -> "{\"id\":\"id-" + name + "\",\"name\":\"" + name + "\"}")
                    .collect(Collectors.joining(",", "{\"folders\":[", "]}"));
            respond(exchange, 200, json);
        });
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> params = new HashMap<>();
        for (String pair : query.split("&")) {
            String[] keyValue = pair.split("=", 2);
            params.put(keyValue[0], keyValue.length > 1 ? keyValue[1] : "");
        }
        return params;
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
