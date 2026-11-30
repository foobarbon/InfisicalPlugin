package io.github.foobarbon.infisicalplugin.infisical.cache.Secrets;

public record SecretEntry(String secretKey, String secretValue, int version, String id, String type) {
}
