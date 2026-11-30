package io.github.foobarbon.infisicalplugin.infisical.login;

import com.intellij.ide.AppLifecycleListener;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Loads the stored token into {@link TokenManager}'s memory on a background thread once the IDE frame
 * is created (before the first project opens), so the first token check in the UI (e.g. opening a
 * run configuration) doesn't read PasswordSafe on the UI thread. If this hasn't run (e.g. plugin
 * installed without restart), the first check simply reads PasswordSafe itself.
 * <p>
 * Uses {@code appFrameCreated} instead of {@code appStarted}, which is internal API and fails the
 * plugin verifier.
 */
public final class TokenPreloader implements AppLifecycleListener {

    private static final Logger LOG = Logger.getInstance(TokenPreloader.class);

    @Override
    public void appFrameCreated(@NotNull List<String> commandLineArgs) {
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                TokenManager.getInstance().preload();
            } catch (RuntimeException e) {
                // Not fatal: the next token check retries the read.
                LOG.warn("Could not preload the Infisical token", e);
            }
        });
    }
}
