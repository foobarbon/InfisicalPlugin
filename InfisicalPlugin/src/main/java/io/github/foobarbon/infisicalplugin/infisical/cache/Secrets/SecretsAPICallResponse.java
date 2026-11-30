package io.github.foobarbon.infisicalplugin.infisical.cache.Secrets;

import java.util.List;

public record SecretsAPICallResponse(List<SecretEntry> secrets) {
}
