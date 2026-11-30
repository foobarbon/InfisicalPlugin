package io.github.foobarbon.infisicalplugin.errorMessages;

import io.github.foobarbon.infisicalplugin.infisical.cache.MissingSelectionException;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.login.LoginUser;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import io.github.foobarbon.infisicalplugin.infisical.settings.InfisicalSettingsConfigurable;
import com.intellij.execution.RunManager;
import com.intellij.execution.RunnerAndConfigurationSettings;
import com.intellij.execution.configurations.RunConfiguration;
import com.intellij.execution.impl.EditConfigurationsDialog;
import com.intellij.execution.impl.RunDialog;
import com.intellij.notification.Notification;
import com.intellij.notification.NotificationAction;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

/**
 * The only place in the plugin that creates error notifications. It also translates exceptions
 * into user-friendly messages, so that no catch block shows raw {@code e.getMessage()} output or
 * silently swallows errors / rethrows them as a RuntimeException.
 */
public final class ErrorNotifier {

    private static final Logger LOG = Logger.getInstance(ErrorNotifier.class);

    public static final String NOT_LOGGED_IN_MESSAGE = "No valid JWT given: user not logged in or token expired";

    private ErrorNotifier() {
    }

    public static void notify(Project project, String message) {
        createNotification(message).notify(project);
    }

    /**
     * The "not logged in" error at the start of a run. Offers to log in directly, and a link to
     * the run configuration (its Infisical section). Without a known configuration (Gradle hook)
     * or when it is not a saved one (e.g. a temporary copy), the link opens the run
     * configurations dialog instead.
     */
    public static void notifyNotLoggedIn(@NotNull Project project, @Nullable RunConfiguration configuration) {
        Notification notification = createNotification(NOT_LOGGED_IN_MESSAGE);
        notification.addAction(logInAction(project));
        notification.addAction(NotificationAction.createSimpleExpiring(
                "Edit run configuration", () -> openRunConfiguration(project, configuration)));
        notification.notify(project);
    }

    private static NotificationAction logInAction(@NotNull Project project) {
        return NotificationAction.createSimpleExpiring("Log in", () -> {
            if (!project.isDisposed()) {
                new LoginUser().login(project);
            }
        });
    }

    private static void openRunConfiguration(@NotNull Project project, @Nullable RunConfiguration configuration) {
        if (project.isDisposed()) {
            return;
        }
        RunnerAndConfigurationSettings settings = configuration == null
                ? null
                : RunManager.getInstance(project).findSettings(configuration);
        if (settings != null) {
            RunDialog.editConfiguration(project, settings, "Edit Run Configuration");
        } else {
            new EditConfigurationsDialog(project).show();
        }
    }

    public static void notify(Project project, Throwable error) {
        LOG.warn("Infisical error", error);
        if (error instanceof InfisicalHttpException httpException && httpException.isAuthError()) {
            TokenManager.getInstance().clearKeypass();
        }
        Notification notification = createNotification(toUserMessage(error));
        if (error instanceof InfisicalHttpException httpException && httpException.isAuthError()) {
            notification.addAction(logInAction(project));
        }
        if (error instanceof InfisicalHttpException) {
            // Auth and network errors are often caused by a wrong instance URL (e.g. the default
            // cloud URL instead of the self-hosted one), so offer a direct way to check it.
            notification.addAction(NotificationAction.createSimpleExpiring(
                    "Open settings", () -> InfisicalSettingsConfigurable.open(project)));
        }
        notification.notify(project);
    }

    private static Notification createNotification(String message) {
        return NotificationGroupManager.getInstance()
                .getNotificationGroup("Infisical Notifications")   // must match the id in plugin.xml exactly
                .createNotification("Infisical", message, NotificationType.ERROR);
    }

    private static String toUserMessage(Throwable error) {
        if (error instanceof InfisicalHttpException httpException) {
            return httpException.getUserMessage();
        }
        if (error instanceof MissingSelectionException) {
            return error.getMessage();
        }
        if (error instanceof IOException) {
            return "Could not read the Infisical configuration (.infisical.json): " + error.getMessage();
        }
        return "Unexpected error: " + error.getMessage();
    }
}
