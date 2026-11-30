package io.github.foobarbon.infisicalplugin.infisical.login;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TokenManager.isUnexpired() is pure (no PasswordSafe), so it runs as a plain unit test. It is called
 * on every UI state update, so malformed tokens must count as invalid instead of throwing.
 */
public class TokenExpiryTest {

    private static final long NOW = 1_800_000_000L;

    @Test
    void futureExp_isUnexpired() {
        assertTrue(TokenManager.isUnexpired(jwt("{\"exp\":" + (NOW + 60) + "}"), NOW));
    }

    @Test
    void expEqualToNow_isStillUnexpired() {
        assertTrue(TokenManager.isUnexpired(jwt("{\"exp\":" + NOW + "}"), NOW));
    }

    @Test
    void pastExp_isExpired() {
        assertFalse(TokenManager.isUnexpired(jwt("{\"exp\":" + (NOW - 1) + "}"), NOW));
    }

    @Test
    void malformedTokens_countAsInvalidInsteadOfThrowing() {
        assertFalse(TokenManager.isUnexpired("", NOW));
        assertFalse(TokenManager.isUnexpired("no-dots-at-all", NOW));
        assertFalse(TokenManager.isUnexpired("header.%%%not-base64%%%.sig", NOW));
        assertFalse(TokenManager.isUnexpired(jwt("this is not json {"), NOW));
        assertFalse(TokenManager.isUnexpired(jwt("[1, 2, 3]"), NOW));
        assertFalse(TokenManager.isUnexpired(jwt("{\"sub\":\"no exp claim\"}"), NOW));
        assertFalse(TokenManager.isUnexpired(jwt("{\"exp\":null}"), NOW));
        assertFalse(TokenManager.isUnexpired(jwt("{\"exp\":\"tomorrow\"}"), NOW));
        assertFalse(TokenManager.isUnexpired(jwt("{\"exp\":{\"nested\":1}}"), NOW));
    }

    private static String jwt(String payload) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + encoder.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".sig";
    }
}
