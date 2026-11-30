package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.nx;

import io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier;
import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.cache.Enviroments.CurrentEnviroments;
import io.github.foobarbon.infisicalplugin.infisical.cache.Enviroments.EnviromentsAPICallResponse;
import io.github.foobarbon.infisicalplugin.infisical.cache.Enviroments.EnvironmentEntry;
import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.ListProjects.ListProjectEntry;
import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.ListProjects.ListProjectsResponse;
import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.SecretClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.UiElements.SecretPathComboBox;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.UiElements.SelectionPanel;
import io.github.foobarbon.infisicalplugin.infisical.login.LoginUser;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenChangeListener;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import io.github.foobarbon.infisicalplugin.infisical.settings.InfisicalSettingsConfigurable;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.ui.InplaceButton;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.event.ItemEvent;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;


/**
 * Minimal replacement for {@link io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettingsEditor}
 * for Nx: NxCommandConfiguration does not include the "Modify options" extension mechanism, so the
 * project/environment selection is offered here in a dialog, opened by double-clicking the
 * "Infisical: Inject secrets" row in the Before launch list
 * (see {@link InjectSecretsBeforeRunTaskProviderNx#configureTask}).
 */
public class InjectSecretsBeforeRunTaskDialogNx extends DialogWrapper implements TokenChangeListener {

    private final Project project;
    private final String initialEnvironment;

    private final ComboBox<String> projectComboBox = new ComboBox<>();
    private final ComboBox<String> environmentComboBox = new ComboBox<>();
    private final SecretPathComboBox secretPathComboBox = new SecretPathComboBox();
    private final JButton loginButton = new JButton("Login");
    private final InplaceButton settingsButton;

    private final Map<String, String> projectNameToId = new HashMap<>();
    private volatile boolean suppressProjectSelectionEvents = false;
    private boolean projectsLoaded = false;
    private boolean environmentsLoaded = false;

    public InjectSecretsBeforeRunTaskDialogNx(@NotNull Project project,
                                               @Nullable String currentProject,
                                               @Nullable String currentEnvironment,
                                               @Nullable String currentSecretPath) {
        super(project);
        this.project = project;
        this.initialEnvironment = currentEnvironment;
        setTitle("Infisical: Select Project/Environment");

        projectComboBox.setPrototypeDisplayValue("XXXXXXXXXXXXXXXXXXXX");
        environmentComboBox.setPrototypeDisplayValue("XXXXXXXXXXXX");
        secretPathComboBox.setPath(currentSecretPath);
        // Shown (disabled) until the real lists are loaded, so the saved selection doesn't look lost.
        projectComboBox.setModel(SelectionPanel.savedValueModel(currentProject));
        environmentComboBox.setModel(SelectionPanel.savedValueModel(currentEnvironment));
        environmentComboBox.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) {
                loadFolders();
            }
        });

        projectComboBox.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED && !suppressProjectSelectionEvents) {
                onProjectSelected(null);
            }
        });

        loginButton.addActionListener(e -> new LoginUser().login(project));
        loginButton.setToolTipText("Log in to Infisical in your browser to load projects, environments and secrets");
        settingsButton = new InplaceButton("Infisical settings (instance URL)", AllIcons.General.Settings,
                e -> InfisicalSettingsConfigurable.open(project));
        updateLoginButtonVisibility();
        updateComboStates();
        TokenManager.getInstance().addTokenChangeListener(this);

        init();
        loadProjects(currentProject);
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        return SelectionPanel.create(projectComboBox, environmentComboBox, secretPathComboBox,
                loginButton, settingsButton);
    }

    /** Disables the dropdowns without a connection (not logged in, or the lists not loaded yet). */
    private void updateComboStates() {
        boolean loggedIn = TokenManager.getInstance().isTokenValid();
        projectComboBox.setEnabled(loggedIn && projectsLoaded);
        environmentComboBox.setEnabled(loggedIn && environmentsLoaded);
        secretPathComboBox.setEnabled(loggedIn && environmentsLoaded);
    }

    @Override
    public void onTokenChanged(String newToken) {
        updateLoginButtonVisibility();
        updateComboStates();
        if (newToken != null) {
            loadProjects(getSelectedProject());
        }
    }

    private void updateLoginButtonVisibility() {
        loginButton.setVisible(!TokenManager.getInstance().isTokenValid());
        loginButton.revalidate();
        loginButton.repaint();
    }

    @Override
    public void dispose() {
        TokenManager.getInstance().removeTokenChangeListener(this);
        super.dispose();
    }

    private void loadProjects(@Nullable String preselect) {
        if (!TokenManager.getInstance().isTokenValid()) {
            ErrorNotifier.notify(project, ErrorNotifier.NOT_LOGGED_IN_MESSAGE);
            return;
        }
        String token = TokenManager.getInstance().getTokenFromKeypass();

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            InfisicalHttpClient httpClient = new InfisicalHttpClient(Cache.resolveBaseUrl());
            SecretClient client = new SecretClient(httpClient);

            ListProjectsResponse response;
            try {
                response = client.listProjects(token);
            } catch (InfisicalHttpException e) {
                ApplicationManager.getApplication().invokeLater(() -> ErrorNotifier.notify(project, e), ModalityState.any());
                return;
            }

            for (ListProjectEntry projectEntry : response.projects()) {
                projectNameToId.put(projectEntry.name(), projectEntry.id());
            }

            String[] fetched = response.projects().stream()
                    .filter(p -> "secret-manager".equals(p.type()))
                    .map(ListProjectEntry::name)
                    .toArray(String[]::new);

            ApplicationManager.getApplication().invokeLater(() -> {
                DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>(fetched);
                if (preselect != null && Arrays.asList(fetched).contains(preselect)) {
                    model.setSelectedItem(preselect);
                }
                suppressProjectSelectionEvents = true;
                projectComboBox.setModel(model);
                suppressProjectSelectionEvents = false;
                projectsLoaded = true;
                updateComboStates();

                onProjectSelected(initialEnvironment);
            }, ModalityState.any());
        });
    }

    private void onProjectSelected(@Nullable String preselectEnvironment) {
        String selectedName = (String) projectComboBox.getSelectedItem();
        if (selectedName == null) {
            return;
        }
        String projectId = projectNameToId.get(selectedName);
        if (projectId == null) {
            return;
        }

        loadEnvironments(projectId, preselectEnvironment);
    }

    private void loadEnvironments(@NotNull String projectId, @Nullable String preselect) {
        if (!TokenManager.getInstance().isTokenValid()) {
            ErrorNotifier.notify(project, ErrorNotifier.NOT_LOGGED_IN_MESSAGE);
            return;
        }
        String token = TokenManager.getInstance().getTokenFromKeypass();

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            InfisicalHttpClient httpClient = new InfisicalHttpClient(Cache.resolveBaseUrl());
            CurrentEnviroments environmentsClient = new CurrentEnviroments(httpClient);

            EnviromentsAPICallResponse response;
            try {
                response = environmentsClient.enviroments(projectId, token);
            } catch (InfisicalHttpException e) {
                ApplicationManager.getApplication().invokeLater(() -> ErrorNotifier.notify(project, e), ModalityState.any());
                return;
            }

            String[] fetched = response.workspace().environments().stream()
                    .map(EnvironmentEntry::slug)
                    .toArray(String[]::new);

            ApplicationManager.getApplication().invokeLater(() -> {
                DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>(fetched);
                if (preselect != null && Arrays.asList(fetched).contains(preselect)) {
                    model.setSelectedItem(preselect);
                }
                environmentComboBox.setModel(model);
                environmentsLoaded = true;
                updateComboStates();
                loadFolders();
            }, ModalityState.any());
        });
    }

    public String getSelectedProject() {
        return (String) projectComboBox.getSelectedItem();
    }

    public String getSelectedProjectId() {
        return projectNameToId.get(getSelectedProject());
    }

    public String getSelectedEnvironment() {
        return (String) environmentComboBox.getSelectedItem();
    }

    /** The selected folder, normalized (e.g. "backend/" -> "/backend"); only valid after doValidate() passed. */
    public String getSelectedSecretPath() {
        return SecretClient.normalizeSecretPath(secretPathComboBox.getPathText());
    }

    @Override
    protected @Nullable ValidationInfo doValidate() {
        try {
            SecretClient.normalizeSecretPath(secretPathComboBox.getPathText());
            return null;
        } catch (IllegalArgumentException e) {
            return new ValidationInfo(e.getMessage(), secretPathComboBox);
        }
    }

    private void loadFolders() {
        String projectId = getSelectedProjectId();
        String environment = getSelectedEnvironment();
        secretPathComboBox.loadFolders(projectId, environment,
                () -> Objects.equals(projectId, getSelectedProjectId())
                        && Objects.equals(environment, getSelectedEnvironment()));
    }
}
