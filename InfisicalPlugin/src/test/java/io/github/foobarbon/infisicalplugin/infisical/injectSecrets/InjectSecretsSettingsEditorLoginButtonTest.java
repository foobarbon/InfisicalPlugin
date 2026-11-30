package io.github.foobarbon.infisicalplugin.infisical.injectSecrets;

import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle.InjectSecretsRunConfigurationExtensionTest;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import javax.swing.JButton;
import javax.swing.JComponent;
import java.awt.Component;
import java.awt.Container;

/**
 * Covers the "expired token forces a fresh login" path end-to-end:
 * TokenManager.isTokenValid() must detect an expired exp claim, clear the stored token, and -
 * via the TokenChangeListener wiring - make InjectSecretsSettingsEditor's login button
 * reappear. See TokenManager.isTokenValid()/clearKeypass() and
 * InjectSecretsSettingsEditor.updateLoginButtonVisibility().
 */
public class InjectSecretsSettingsEditorLoginButtonTest extends BasePlatformTestCase {

    private InjectSecretsSettingsEditor editor;

    @Override
    protected void tearDown() throws Exception {
        try {
            if (editor != null) {
                editor.disposeEditor();
            }
            TokenManager.getInstance().clearKeypass();
        } finally {
            super.tearDown();
        }
    }

    public void testExpiredToken_loginButtonVisibleRightAway_andTokenCleared() {
        TokenManager.getInstance().setTokenInKeypass(InjectSecretsRunConfigurationExtensionTest.fakeJwt(-3600));

        editor = new InjectSecretsSettingsEditor();
        JButton loginButton = findLoginButton(editor);

        // updateLoginButtonVisibility() checks validity (not just presence), so an expired token
        // shows the button already when the editor is created, and is removed in the process.
        assertTrue(loginButton.isVisible());
        assertNull(TokenManager.getInstance().getTokenFromKeypass());
    }

    public void testMalformedToken_loginButtonVisible_insteadOfThrowing() {
        TokenManager.getInstance().setTokenInKeypass("not-a-jwt");

        editor = new InjectSecretsSettingsEditor();
        JButton loginButton = findLoginButton(editor);

        assertTrue(loginButton.isVisible());
        assertNull(TokenManager.getInstance().getTokenFromKeypass());
    }

    public void testTokenExpiringWhileEditorIsOpen_loginButtonReappearsOnNextCheck() {
        TokenManager.getInstance().setTokenInKeypass(InjectSecretsRunConfigurationExtensionTest.fakeJwt(3600));
        editor = new InjectSecretsSettingsEditor();
        JButton loginButton = findLoginButton(editor);
        assertFalse(loginButton.isVisible());

        // Simulates the token running out while the dialog is open: the next validity check
        // (e.g. from loading projects) clears it, and the listener shows the button again.
        TokenManager.getInstance().setTokenInKeypass(InjectSecretsRunConfigurationExtensionTest.fakeJwt(-1));
        boolean isValid = TokenManager.getInstance().isTokenValid();

        assertFalse(isValid);
        assertTrue(loginButton.isVisible());
    }

    public void testValidToken_isTokenValid_doesNotClearTokenOrShowLoginButton() {
        TokenManager.getInstance().setTokenInKeypass(InjectSecretsRunConfigurationExtensionTest.fakeJwt(3600));

        editor = new InjectSecretsSettingsEditor();
        JButton loginButton = findLoginButton(editor);
        assertFalse(loginButton.isVisible());

        boolean isValid = TokenManager.getInstance().isTokenValid();

        assertTrue(isValid);
        assertNotNull(TokenManager.getInstance().getTokenFromKeypass());
        assertFalse(loginButton.isVisible());
    }

    private static JButton findLoginButton(InjectSecretsSettingsEditor editor) {
        JComponent panel = editor.createEditor();
        JButton loginButton = findButtonByText(panel, "Login");
        if (loginButton == null) {
            throw new IllegalStateException("No JButton found in InjectSecretsSettingsEditor's panel");
        }
        return loginButton;
    }

    // Since the topRow/bottomRow split in createEditor(), the login button sits in a nested
    // panel, no longer directly in the returned root panel - hence the recursive search.
    private static JButton findButtonByText(Container container, String text) {
        for (Component component : container.getComponents()) {
            if (component instanceof JButton button && text.equals(button.getText())) {
                return button;
            }
            if (component instanceof Container childContainer) {
                JButton found = findButtonByText(childContainer, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
