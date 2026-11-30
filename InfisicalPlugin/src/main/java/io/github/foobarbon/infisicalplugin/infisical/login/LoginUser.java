package io.github.foobarbon.infisicalplugin.infisical.login;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.login.LoginCallBackServer;
import com.intellij.ide.BrowserUtil;
import com.intellij.openapi.project.Project;

import java.io.IOException;
import java.net.BindException;

public class LoginUser {
    public static final int LOGIN_CALLBACK_PORT = 8010;

    public void login(Project project) {
        LoginCallBackServer server = new LoginCallBackServer(TokenManager.getInstance());
        TokenManager.getInstance().addTokenChangeListener(new TokenChangeListener() {
            @Override
            public void onTokenChanged(String token) {
                TokenManager.getInstance().removeTokenChangeListener(this);
            }
        });
        try {
            server.startServer();
            BrowserUtil.browse(buildLoginUrl());
        } catch (BindException ex) {
            // Handled here instead of in ErrorNotifier, which treats IOExceptions as .infisical.json read errors.
            ErrorNotifier.notify(project, "Login could not start: port " + LOGIN_CALLBACK_PORT
                    + " is already in use. Another IDE may still be waiting for a browser login: finish it there,"
                    + " or wait " + LoginCallBackServer.DEFAULT_TIMEOUT.toMinutes() + " minutes and try again.");
        } catch (IOException ex) {
            ErrorNotifier.notify(project, "Login could not start the local callback server: " + ex.getMessage());
        }
    }

    private static String buildLoginUrl() {
        return Cache.resolveBaseUrl() + "/login?callback_port=" + LOGIN_CALLBACK_PORT;
    }
}
