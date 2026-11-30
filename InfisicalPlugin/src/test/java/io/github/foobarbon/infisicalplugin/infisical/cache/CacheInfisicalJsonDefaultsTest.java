package io.github.foobarbon.infisicalplugin.infisical.cache;

import com.intellij.openapi.project.Project;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * .infisical.json is optional and read-only: it only provides defaults for run configurations
 * without a selection of their own, and the plugin never creates it.
 */
class CacheInfisicalJsonDefaultsTest {

    @TempDir
    Path projectDir;

    @Test
    void missingFile_meansNoDefaults() throws IOException {
        assertEquals(Map.of(), Cache.readInfisicalJsonDefaults(projectAt(projectDir)));
    }

    @Test
    void emptyFile_meansNoDefaults() throws IOException {
        Files.writeString(projectDir.resolve(".infisical.json"), "");

        assertEquals(Map.of(), Cache.readInfisicalJsonDefaults(projectAt(projectDir)));
    }

    @Test
    void existingFile_providesDefaults() throws IOException {
        Files.writeString(projectDir.resolve(".infisical.json"),
                "{\"workspaceId\":\"ws-1\",\"defaultEnvironment\":\"dev\"}");

        assertEquals(Map.of("workspaceId", "ws-1", "defaultEnvironment", "dev"),
                Cache.readInfisicalJsonDefaults(projectAt(projectDir)));
    }

    @Test
    void loadSecrets_withoutSelectionOrDefaults_failsWithClearMessage() {
        MissingSelectionException e = assertThrows(MissingSelectionException.class,
                () -> Cache.getInstance().loadSecrets(projectAt(projectDir), new SecretSelection(null, null, null)));
        assertEquals("No Infisical project/environment selected. "
                + "Select one in the Infisical settings of the run configuration.", e.getMessage());
        assertFalse(Files.exists(projectDir.resolve(".infisical.json")), "the plugin must not create the file");
    }

    /** Minimal Project stub: the .infisical.json helpers only need getBasePath(). */
    private static Project projectAt(Path dir) {
        return (Project) Proxy.newProxyInstance(
                Project.class.getClassLoader(),
                new Class<?>[]{Project.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBasePath" -> dir.toString();
                    case "toString" -> "TestProject(" + dir + ")";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
