package io.github.foobarbon.infisicalplugin.infisical.injectSecrets;

import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.openapi.util.Key;

import java.util.HashMap;
import java.util.Map;

/**
 * Temporary injection of secrets into env vars that belong to a persisted run configuration
 * (Python: {@code config.getEnvs()}, Maven: {@code MavenRunnerSettings}, Nx: {@code NxRunSettings}).
 * Those objects are saved
 * to {@code .idea/workspace.xml}, so the secrets must only live there between
 * {@code processStartScheduled} (inject) and {@code processStarted}/{@code processNotStarted}
 * (remove) - by then the platform has already copied the env into the started process.
 * <p>
 * Only keys that were actually added are removed again, and only while they still hold the
 * injected value, so env vars the user set themselves are never touched.
 */
public final class InjectedEnvVars {

    private static final Key<Map<String, String>> ADDED = Key.create("io.github.foobarbon.infisicalplugin.injectedEnvVars");

    private InjectedEnvVars() {
    }

    /**
     * Returns {@code current} plus every secret whose key is not set yet (the user's own value wins)
     * and records the added entries in {@code added}.
     */
    public static Map<String, String> merge(Map<String, String> current, Map<String, String> secrets,
                                            Map<String, String> added) {
        Map<String, String> merged = new HashMap<>(current);
        secrets.forEach((key, value) -> {
            if (!merged.containsKey(key)) {
                merged.put(key, value);
                added.put(key, value);
            }
        });
        return merged;
    }

    /** Returns {@code current} without the injected entries that still have their injected value. */
    public static Map<String, String> withoutInjected(Map<String, String> current, Map<String, String> added) {
        Map<String, String> cleaned = new HashMap<>(current);
        added.forEach(cleaned::remove);
        return cleaned;
    }

    /** Remembers what was injected for this execution, so the matching cleanup can undo exactly that. */
    public static void remember(ExecutionEnvironment env, Map<String, String> added) {
        env.putUserData(ADDED, added.isEmpty() ? null : added);
    }

    /** Returns (and forgets) what was injected for this execution; null if nothing was injected. */
    public static Map<String, String> takeRemembered(ExecutionEnvironment env) {
        Map<String, String> added = env.getUserData(ADDED);
        env.putUserData(ADDED, null);
        return added;
    }
}
