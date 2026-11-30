package io.github.foobarbon.infisicalplugin.infisical.login;

import com.intellij.credentialStore.CredentialAttributes;
import com.intellij.credentialStore.CredentialAttributesKt;
import com.intellij.credentialStore.Credentials;
import com.intellij.ide.passwordSafe.PasswordSafe;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

/**
 * TokenManager keeps the token in memory after the first PasswordSafe read (reading PasswordSafe on
 * the UI thread is reported as a slow operation). Needs a platform test for the real PasswordSafe.
 */
public class TokenManagerCacheTest extends BasePlatformTestCase {

    private final TokenManager tokenManager = TokenManager.getInstance();

    @Override
    protected void tearDown() throws Exception {
        try {
            tokenManager.clearKeypass();
        } finally {
            super.tearDown();
        }
    }

    public void testSetAndClear_updateBothMemoryAndPasswordSafe() {
        tokenManager.setTokenInKeypass("token-1");
        assertEquals("token-1", tokenManager.getTokenFromKeypass());
        assertEquals("token-1", readPasswordSafe());

        tokenManager.clearKeypass();
        assertNull(tokenManager.getTokenFromKeypass());
        assertNull(readPasswordSafe());
    }

    public void testRepeatedReads_useMemoryInsteadOfPasswordSafe() {
        tokenManager.setTokenInKeypass("token-1");
        // Changed behind TokenManager's back: it must keep answering from memory.
        PasswordSafe.getInstance().set(attributes(), new Credentials("infisical", "changed-elsewhere"));

        assertEquals("token-1", tokenManager.getTokenFromKeypass());
    }

    public void testListenersStillNotified() {
        String[] received = {"unset"};
        TokenChangeListener listener = token -> received[0] = token;
        tokenManager.addTokenChangeListener(listener);
        try {
            tokenManager.setTokenInKeypass("token-2");
            assertEquals("token-2", received[0]);
            tokenManager.clearKeypass();
            assertNull(received[0]);
        } finally {
            tokenManager.removeTokenChangeListener(listener);
        }
    }

    private static String readPasswordSafe() {
        Credentials credentials = PasswordSafe.getInstance().get(attributes());
        return credentials != null ? credentials.getPasswordAsString() : null;
    }

    private static CredentialAttributes attributes() {
        return new CredentialAttributes(CredentialAttributesKt.generateServiceName("InfisicalPlugin", "jwtToken"));
    }
}
