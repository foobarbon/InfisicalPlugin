package io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.Folders;

import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.SecretClient;
import io.github.foobarbon.infisicalplugin.infisical.http.HttpApiResponse;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import com.google.gson.Gson;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * Lists the folders of an Infisical environment, for the "Path" dropdown of the run configuration.
 * <p>
 * The tree is walked one level at a time (non-recursive requests) and the full paths are built
 * here, because the docs of the recursive mode do not say what its "relativePath" field contains.
 */
public class FolderClient {

    private static final String FOLDERS_PATH_V2 = "/api/v2/folders";
    private static final String FOLDERS_PATH_V1 = "/api/v1/folders";
    /** Upper bound so a huge folder tree cannot trigger hundreds of requests from the UI. */
    static final int MAX_FOLDERS = 200;

    private final InfisicalHttpClient httpClient;
    private final Gson gson = new Gson();

    public FolderClient(InfisicalHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * All folder paths of the environment in tree order, starting with "/", e.g.
     * {@code ["/", "/backend", "/backend/api", "/frontend"]}. Siblings are sorted by name; folder
     * names that are not valid secret paths are skipped (with their sub-folders).
     */
    public List<String> listAllPaths(String projectId, String environment, String token) throws InfisicalHttpException {
        List<String> paths = new ArrayList<>();
        Deque<String> toVisit = new ArrayDeque<>();
        toVisit.push(SecretClient.ROOT_SECRET_PATH);
        while (!toVisit.isEmpty() && paths.size() < MAX_FOLDERS) {
            String path = toVisit.pop();
            paths.add(path);

            List<String> children = new ArrayList<>(listFolderNames(projectId, environment, path, token));
            children.sort(Comparator.reverseOrder()); // pushed in reverse, so they are visited A..Z
            for (String child : children) {
                String childPath = SecretClient.ROOT_SECRET_PATH.equals(path) ? "/" + child : path + "/" + child;
                if (isValidPath(childPath)) {
                    toVisit.push(childPath);
                }
            }
        }
        return paths;
    }

    /** Names of the direct sub-folders of {@code path}. Uses v2 and falls back to v1 on older servers. */
    public List<String> listFolderNames(String projectId, String environment, String path, String token) throws InfisicalHttpException {
        String query = "?environment=" + encode(environment) + "&path=" + encode(path);
        Map<String, String> headers = Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token);
        HttpApiResponse response;
        try {
            response = httpClient.send("GET", FOLDERS_PATH_V2 + query + "&projectId=" + encode(projectId), headers, null);
        } catch (InfisicalHttpException e) {
            if (e.getStatusCode() != 404) {
                throw e;
            }
            response = httpClient.send("GET", FOLDERS_PATH_V1 + query + "&workspaceId=" + encode(projectId), headers, null);
        }
        FoldersResponse folders = gson.fromJson(response.body(), FoldersResponse.class);
        if (folders == null || folders.folders() == null) {
            return List.of();
        }
        return folders.folders().stream()
                .map(FoldersResponse.FolderEntry::name)
                .filter(name -> name != null && !name.isBlank())
                .toList();
    }

    private static boolean isValidPath(String path) {
        try {
            SecretClient.normalizeSecretPath(path);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
