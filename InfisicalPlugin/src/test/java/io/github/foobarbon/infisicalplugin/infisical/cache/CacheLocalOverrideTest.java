package io.github.foobarbon.infisicalplugin.infisical.cache;

import com.google.gson.Gson;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Objects;

/**
 * applyLocalEnvironment() does real file I/O against the project's base directory (it needs to
 * create/read .infisical.local.json there), so - unlike CacheEnvironmentSwitchTest/
 * CacheVersionControlTest, which only need network I/O - this needs a real, writable Project.
 * BasePlatformTestCase provides that (same approach as InjectIntoGradleProcessTest).
 */
public class CacheLocalOverrideTest extends BasePlatformTestCase {

    private final Cache cache = Cache.getInstance();
    private Path localOverridePath;

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        cache.getSecrets().clear();
        Path projectBasePath = Paths.get(Objects.requireNonNull(getProject().getBasePath()));
        Files.createDirectories(projectBasePath);
        localOverridePath = projectBasePath.resolve(".infisical.local.json");
    }

    @Override
    protected void tearDown() throws Exception {
        try {
            cache.getSecrets().clear();
            Files.deleteIfExists(localOverridePath);
        } finally {
            super.tearDown();
        }
    }

    public void testApplyLocalEnvironment_noUserSpecificSecrets_neverCreatesFile() throws IOException {
        cache.getSecrets().put("PLAIN_KEY", "just-a-value");

        cache.applyLocalEnvironment(getProject());

        assertFalse(Files.exists(localOverridePath));
        assertEquals("just-a-value", cache.getSecrets().get("PLAIN_KEY"));
    }

    public void testApplyLocalEnvironment_noFileWithUserSpecificSecret_leavesSecretUntouchedAndNeverCreatesFile() throws IOException {
        cache.getSecrets().put("APP_CONFIG_ROOT", "C:/Users/dev/workspace/app-config");

        cache.applyLocalEnvironment(getProject());

        // .infisical.local.json is a purely manual, opt-in override file for rare local
        // debugging - applyLocalEnvironment no longer scaffolds/forces one into existence.
        assertFalse(Files.exists(localOverridePath));
        assertEquals("C:/Users/dev/workspace/app-config", cache.getSecrets().get("APP_CONFIG_ROOT"));
    }

    public void testApplyLocalEnvironment_fileHasRealOverride_appliesItToSecrets() throws IOException {
        cache.getSecrets().put("APP_CONFIG_ROOT", "C:/Users/dev/workspace/app-config");
        writeLocalOverrideFile(Map.of("APP_CONFIG_ROOT", "C:/Users/me/workspace/app-config"));

        cache.applyLocalEnvironment(getProject());

        assertEquals("C:/Users/me/workspace/app-config", cache.getSecrets().get("APP_CONFIG_ROOT"));
    }

    public void testApplyLocalEnvironment_fileHasBlankOverride_doesNotOverwriteRawValue() throws IOException {
        cache.getSecrets().put("APP_CONFIG_ROOT", "C:/Users/dev/workspace/app-config");
        writeLocalOverrideFile(Map.of("APP_CONFIG_ROOT", ""));

        cache.applyLocalEnvironment(getProject());

        assertEquals("C:/Users/dev/workspace/app-config", cache.getSecrets().get("APP_CONFIG_ROOT"));
    }

    public void testApplyLocalEnvironment_keyMissingFromFile_leavesThatSecretAtItsRawValue() throws IOException {
        writeLocalOverrideFile(Map.of("EXISTING_KEY", "C:/Users/Fabian/existing"));
        cache.getSecrets().put("EXISTING_KEY", "C:/Users/dev/existing");
        cache.getSecrets().put("NEW_KEY", "C:/Users/dev/new-from-other-environment");

        cache.applyLocalEnvironment(getProject());

        assertEquals("C:/Users/Fabian/existing", cache.getSecrets().get("EXISTING_KEY"));
        // NEW_KEY has no entry in the manually maintained override file - applyLocalEnvironment
        // no longer scaffolds it in, it just leaves the raw value alone.
        assertEquals("C:/Users/dev/new-from-other-environment", cache.getSecrets().get("NEW_KEY"));
    }

    public void testApplyLocalEnvironment_nonPathSecret_isNeverRequiredInOverrideFile() throws IOException {
        cache.getSecrets().put("API_KEY", "sk-not-a-path-1234");

        cache.applyLocalEnvironment(getProject());

        assertEquals("sk-not-a-path-1234", cache.getSecrets().get("API_KEY"));
    }

    private void writeLocalOverrideFile(Map<String, String> content) {
        try {
            Files.writeString(localOverridePath, new Gson().toJson(content));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
