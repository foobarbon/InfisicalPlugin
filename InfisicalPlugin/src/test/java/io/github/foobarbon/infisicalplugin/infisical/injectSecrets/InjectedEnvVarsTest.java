package io.github.foobarbon.infisicalplugin.infisical.injectSecrets;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Python/Maven inject secrets into env vars that are saved with the run configuration; after the
 * start, exactly the injected entries must be removed again so no secret is written to disk.
 */
class InjectedEnvVarsTest {

    @Test
    void merge_addsSecretsAndKeepsUserValues() {
        Map<String, String> added = new HashMap<>();

        Map<String, String> merged = InjectedEnvVars.merge(
                Map.of("USER_VAR", "mine", "DB_PASSWORD", "local"),
                Map.of("DB_PASSWORD", "secret", "API_KEY", "key"),
                added);

        assertEquals(Map.of("USER_VAR", "mine", "DB_PASSWORD", "local", "API_KEY", "key"), merged);
        assertEquals(Map.of("API_KEY", "key"), added, "only keys that were not set by the user are recorded");
    }

    @Test
    void injectThenRemove_restoresOriginalEnv() {
        Map<String, String> original = Map.of("USER_VAR", "mine");
        Map<String, String> added = new HashMap<>();

        Map<String, String> merged = InjectedEnvVars.merge(original, Map.of("API_KEY", "key", "TOKEN", "t"), added);

        assertEquals(original, InjectedEnvVars.withoutInjected(merged, added));
    }

    @Test
    void remove_keepsEntriesTheUserChangedInTheMeantime() {
        Map<String, String> added = Map.of("API_KEY", "key");

        Map<String, String> cleaned = InjectedEnvVars.withoutInjected(
                Map.of("API_KEY", "user-edited", "USER_VAR", "mine"), added);

        assertEquals(Map.of("API_KEY", "user-edited", "USER_VAR", "mine"), cleaned);
    }
}
