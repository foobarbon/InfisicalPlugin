package io.github.foobarbon.infisicalplugin.infisical.cache;

/**
 * What one run should load from Infisical: project, environment and folder. Any of them may be
 * null; {@link Cache#loadSecrets} then falls back to the optional .infisical.json (project,
 * environment) or the root folder "/" (secret path).
 * <p>
 * Passed explicitly per run instead of being stored in a shared field, so runs of different
 * run configurations or IDE projects can never pick up each other's selection.
 */
public record SecretSelection(String projectId, String environment, String secretPath) {
}
