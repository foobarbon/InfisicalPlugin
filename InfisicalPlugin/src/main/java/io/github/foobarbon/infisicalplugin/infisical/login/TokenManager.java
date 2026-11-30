package io.github.foobarbon.infisicalplugin.infisical.login;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.intellij.credentialStore.CredentialAttributes;
import com.intellij.credentialStore.CredentialAttributesKt;
import com.intellij.ide.passwordSafe.PasswordSafe;
import com.intellij.credentialStore.Credentials;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import java.util.Base64;

/**
 * Holds the Infisical login token. The token is persisted in the IDE's PasswordSafe, but kept in
 * memory after the first read: reading PasswordSafe is a "slow operation" that the platform reports
 * as an error on the UI thread (EDT), and the run configuration UI checks the token on every update.
 * All writes go through this class, so the in-memory copy stays in sync within this IDE.
 */
public class TokenManager {
    private static final TokenManager INSTANCE = new TokenManager();
    private final List<TokenChangeListener> listeners = new ArrayList<>();

    private final Object loadLock = new Object();
    private volatile boolean loaded = false;
    private volatile String cachedToken;

    private TokenManager() {
    }

    public static TokenManager getInstance() {
        return INSTANCE;
    }

    /**
     * Reads the token from PasswordSafe into memory, if not done yet. Called on a background thread
     * at IDE startup ({@link TokenPreloader}), so the UI thread never has to wait for the read.
     */
    public void preload() {
        getTokenFromKeypass();
    }

    public String getTokenFromKeypass() {
        if (!loaded) {
            synchronized (loadLock) {
                if (!loaded) {
                    Credentials credentials = PasswordSafe.getInstance().get(credentialAttributes());
                    cachedToken = credentials != null ? credentials.getPasswordAsString() : null;
                    loaded = true;
                }
            }
        }
        return cachedToken;
    }

    public void setTokenInKeypass(String token) {
        PasswordSafe.getInstance().set(credentialAttributes(), new Credentials("infisical", token));
        updateCache(token);
        notifyListeners(token);
    }

    public void clearKeypass() {
        PasswordSafe.getInstance().set(credentialAttributes(), null);
        updateCache(null);
        notifyListeners(null);
    }

    private void updateCache(String token) {
        synchronized (loadLock) {
            cachedToken = token;
            loaded = true;
        }
    }

    private static CredentialAttributes credentialAttributes() {
        return new CredentialAttributes(CredentialAttributesKt.generateServiceName("InfisicalPlugin", "jwtToken"));
    }

    public void addTokenChangeListener(TokenChangeListener listener) {
        listeners.add(listener);
    }

    public void removeTokenChangeListener(TokenChangeListener listener) {
        listeners.remove(listener);
    }

    private void notifyListeners(String token) {
        for (TokenChangeListener listener : new ArrayList<>(listeners)) {
            listener.onTokenChanged(token);
        }
    }

    /**
     * Whether a usable token is stored. An expired or malformed token is removed, which notifies the
     * listeners (so e.g. the login button shows up again).
     */
    public boolean isTokenValid()
    {
        String token = getTokenFromKeypass();
        if (token == null) {
            return false;
        }
        if (!isUnexpired(token, Instant.now().getEpochSecond())) {
            clearKeypass();
            return false;
        }
        return true;
    }

    /**
     * Checks the "exp" claim of a JWT. Anything that isn't a readable JWT with a numeric "exp"
     * counts as invalid instead of throwing, since this runs on every UI state update.
     */
    static boolean isUnexpired(String token, long nowEpochSeconds) {
        String[] tokenParts = token.split("\\.");
        if (tokenParts.length < 2) {
            return false;
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(tokenParts[1]);
            JsonElement payload = JsonParser.parseString(new String(decoded, StandardCharsets.UTF_8));
            if (!payload.isJsonObject()) {
                return false;
            }
            JsonElement exp = payload.getAsJsonObject().get("exp");
            if (exp == null || !exp.isJsonPrimitive() || !exp.getAsJsonPrimitive().isNumber()) {
                return false;
            }
            return exp.getAsLong() >= nowEpochSeconds;
        } catch (IllegalArgumentException | JsonParseException e) {
            // Payload not Base64url or not JSON (NumberFormatException is an IllegalArgumentException too).
            return false;
        }
    }
}