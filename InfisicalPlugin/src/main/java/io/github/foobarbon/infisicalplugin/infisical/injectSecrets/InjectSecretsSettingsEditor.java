package io.github.foobarbon.infisicalplugin.infisical.injectSecrets;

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
import io.github.foobarbon.infisicalplugin.infisical.login.TokenChangeListener;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import io.github.foobarbon.infisicalplugin.infisical.settings.InfisicalSettingsConfigurable;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.ide.BrowserUtil;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.options.SettingsEditor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.InplaceButton;

import org.jetbrains.annotations.NotNull;

import io.github.foobarbon.infisicalplugin.infisical.login.LoginUser;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.event.ItemEvent;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import com.intellij.icons.AllIcons;


public class InjectSecretsSettingsEditor extends SettingsEditor<RunConfigurationBase<?>> implements TokenChangeListener {

    // Empty and disabled until the lists are loaded from Infisical (see updateComboStates()).
    private final ComboBox<String> environmentComboBox = new ComboBox<>();
    private final ComboBox<String> projectComboBox = new ComboBox<>();
    private final SecretPathComboBox secretPathComboBox = new SecretPathComboBox();

    private final JButton loginButton = new JButton("Login");
    // Plain clickable icon (no button border), opens the selected folder in the Infisical web app.
    private final InplaceButton linkButton = new InplaceButton(
            "Open in Infisical", AllIcons.General.Information, e -> openSelectedFolderInInfisical());
    private final InplaceButton settingsButton = new InplaceButton(
            "Infisical settings (instance URL)", AllIcons.General.Settings,
            e -> InfisicalSettingsConfigurable.open(configuration != null ? configuration.getProject() : null));

    private static RunConfigurationBase<?> configuration;
    private JPanel rootPanel;

    private volatile boolean environmentsLoaded = false;
    private volatile boolean projectsLoaded = false;
    private volatile boolean suppressProjectSelectionEvents = false;

    private  Map<String,String> projectNameToId = new HashMap<>();
    // The web app needs the organizations prefix in the URL (without it you land on the wrong
    // page). No hardcoded value, because the Marketplace version is used by users with
    // different organizations: the orgId comes from GET /api/v1/projects.
    private static final Map<String,String> projectIdToOrgId = new ConcurrentHashMap<>();
    private static final String PROJECT_VIEW_PATH = "/projects/secret-management/";
    private String ProjectId;

    public InjectSecretsSettingsEditor(){
        loginButton.addActionListener(e -> new LoginUser().login(configuration.getProject()));

        loginButton.setToolTipText("Log in to Infisical in your browser to load projects, environments and secrets");

        TokenManager.getInstance().addTokenChangeListener(this);

        projectComboBox.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED && !suppressProjectSelectionEvents) {
                onProjectSelected();
            }
        });

        projectComboBox.setPrototypeDisplayValue("XXXXXXXXXXXXXXXXXXXX"); // for the padding inside the run config itself
        environmentComboBox.setPrototypeDisplayValue("XXXXXXXXXXXX");

        environmentComboBox.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) {
                loadFolders(currentProjectId(), (String) environmentComboBox.getSelectedItem());
            }
        });

        updateLoginButtonVisibility();
        updateComboStates();
    }

    /**
     * Without a connection (not logged in, or the lists not loaded yet / loading failed) the
     * dropdowns are disabled instead of offering placeholder entries. The path needs a loaded
     * environment, since its folders are listed per environment.
     */
    private void updateComboStates() {
        boolean loggedIn = TokenManager.getInstance().isTokenValid();
        projectComboBox.setEnabled(loggedIn && projectsLoaded);
        environmentComboBox.setEnabled(loggedIn && environmentsLoaded);
        secretPathComboBox.setEnabled(loggedIn && environmentsLoaded);
    }

    @Override
    protected void disposeEditor() {
        TokenManager.getInstance().removeTokenChangeListener(this);
        super.disposeEditor();
    }

    @Override
    public void onTokenChanged(String newToken) {
        updateLoginButtonVisibility();
        updateComboStates();
        if (newToken != null) {
            loadEnvironments(currentProjectId());
            loadProjects();
        }
    }

    private void updateLoginButtonVisibility() {
        loginButton.setVisible(!TokenManager.getInstance().isTokenValid());
        loginButton.revalidate();
        loginButton.repaint();
    }

    @Override
    protected void resetEditorFrom(@NotNull RunConfigurationBase<?> configuration) {
        this.configuration = configuration;

        InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(configuration);
        // Until the real lists are loaded, the (disabled) dropdowns show the saved selection, so it
        // doesn't look lost while logged out. applyEditorTo() only saves them once they are loaded.
        if (!environmentsLoaded) {
            environmentComboBox.setModel(SelectionPanel.savedValueModel(settings.selectedEnvironment));
        }
        if (!projectsLoaded) {
            suppressProjectSelectionEvents = true;
            projectComboBox.setModel(SelectionPanel.savedValueModel(settings.selectedProject));
            suppressProjectSelectionEvents = false;
        }
        environmentComboBox.setSelectedItem(settings.selectedEnvironment);
        projectComboBox.setSelectedItem(settings.selectedProject);
        secretPathComboBox.setPath(settings.selectedSecretPath);

        loadEnvironments(currentProjectId());
        loadProjects();
    }

    /** Opens a page of the given Infisical project in the browser (start page if the project is unknown). */
    public static void openInfisicalDashboard(String projectId, String page) {
        String orgId = projectId != null ? projectIdToOrgId.get(projectId) : null;
        BrowserUtil.browse(buildDashboardUrl(Cache.resolveBaseUrl(), orgId, projectId, page));
    }

    private void openSelectedFolderInInfisical() {
        openInfisicalDashboard(currentProjectId(),
                dashboardPageFor((String) environmentComboBox.getSelectedItem(), secretPathComboBox.getPathText()));
    }

    /**
     * The Infisical project this run configuration points to: the project picked in the dropdown,
     * else the one saved in the run configuration, else the optional default from .infisical.json.
     */
    private String currentProjectId() {
        String selectedName = (String) projectComboBox.getSelectedItem();
        String selectedId = selectedName != null ? projectNameToId.get(selectedName) : null;
        if (selectedId != null) {
            return selectedId;
        }
        if (configuration == null) {
            return null;
        }
        String savedId = InjectSecretsSettings.getOrCreate(configuration).selectedProjectId;
        return savedId != null ? savedId : resolveInfisicalJsonValue("workspaceId");
    }

    /** Fills the Path dropdown; late results for a no longer selected project/environment are dropped. */
    private void loadFolders(String projectId, String environment) {
        secretPathComboBox.loadFolders(projectId, environment,
                () -> Objects.equals(environment, environmentComboBox.getSelectedItem())
                        && Objects.equals(projectId, currentProjectId()));
    }

    /**
     * Page inside the project for the info icon: the secrets view of the given folder, e.g.
     * {@code secrets/dev?secretPath=%2Fbackend}. Falls back to the project overview ("project root")
     * when no folder is specified (empty or "/"), no environment is selected yet, or the path is invalid.
     */
    static String dashboardPageFor(String environment, String secretPath) {
        String path;
        try {
            path = SecretClient.normalizeSecretPath(secretPath);
        } catch (IllegalArgumentException e) {
            return "overview";
        }
        if (SecretClient.ROOT_SECRET_PATH.equals(path) || environment == null || environment.isBlank()) {
            return "overview";
        }
        return "secrets/" + URLEncoder.encode(environment, StandardCharsets.UTF_8)
                + "?secretPath=" + URLEncoder.encode(path, StandardCharsets.UTF_8);
    }

    /**
     * Builds the link into the Infisical web app: {@code <base>/organizations/<orgId>/projects/secret-management/<projectId>/<page>}.
     * Without a project (none selected yet) or without a known orgId (project list not loaded yet)
     * it opens the start page - from there the web app redirects into the organization itself.
     */
    static String buildDashboardUrl(String baseUrl, String orgId, String projectId, String page) {
        if (projectId == null || projectId.isBlank() || orgId == null || orgId.isBlank()) {
            return baseUrl;
        }
        String relativePage = page.startsWith("/") ? page.substring(1) : page;
        return baseUrl + "/organizations/" + orgId + PROJECT_VIEW_PATH + projectId + "/" + relativePage;
    }

    private void loadProjects()
    {
        if (configuration == null) {
            return;
        }
        if (!TokenManager.getInstance().isTokenValid()) {
            ErrorNotifier.notify(configuration.getProject(),ErrorNotifier.NOT_LOGGED_IN_MESSAGE);
            return;
        }
        String token = TokenManager.getInstance().getTokenFromKeypass();
        InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(configuration);

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            InfisicalHttpClient httpClient = new InfisicalHttpClient(Cache.resolveBaseUrl());
            SecretClient client = new SecretClient(httpClient);

            ListProjectsResponse response;
            try {
                response = client.listProjects(token);
            } catch (InfisicalHttpException e) {
                ApplicationManager.getApplication().invokeLater(
                        () -> ErrorNotifier.notify(configuration.getProject(), e),
                        ModalityState.any());
                return;
            }

            for(ListProjectEntry projectEntry : response.projects())
            {
                projectNameToId.put(projectEntry.name(), projectEntry.id());
                if (projectEntry.id() != null && projectEntry.orgId() != null) {
                    projectIdToOrgId.put(projectEntry.id(), projectEntry.orgId());
                }
            }

            String defaultProjectName = resolveProjectName(resolveInfisicalJsonValue("workspaceId"));
            // Match the saved project by ID first, so renaming the project in Infisical keeps the selection.
            String savedProjectName = resolveProjectName(settings.selectedProjectId);
            String runConfigProjectName = savedProjectName != null ? savedProjectName : settings.selectedProject;

            String[] fetched = response.projects().stream()
                    .filter(p -> "secret-manager".equals(p.type()))
                    .map(ListProjectEntry::name)
                    .toArray(String[]::new);

            ApplicationManager.getApplication().invokeLater(() -> {
                DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>(fetched);
                String preselected = pickPreselection(defaultProjectName, runConfigProjectName, fetched);
                String toSelect = projectToSelect(preselected, fetched);
                // Deliberately left empty without a saved selection, default or single project: otherwise
                // DefaultComboBoxModel silently selects the first entry without onProjectSelected() running,
                // so the dropdown would show a project that was never really selected (and whose
                // environments were never loaded).
                model.setSelectedItem(toSelect);
                suppressProjectSelectionEvents = true;
                projectComboBox.setModel(model);
                suppressProjectSelectionEvents = false;
                projectsLoaded = true;
                updateComboStates();
                if (preselected == null && toSelect != null) {
                    // Auto-selected single project: nothing has loaded its environments and folders yet.
                    onProjectSelected();
                }
            }, ModalityState.any());
        });
    }

    /**
     * Reads a single default (e.g. "workspaceId", "defaultEnvironment") from the optional
     * .infisical.json. A missing file is fine (null); a file that exists but cannot be read
     * gives the user an error message.
     */
    private static String resolveInfisicalJsonValue(String key) {
        Project project = configuration.getProject();
        try {
            return Cache.readInfisicalJsonDefaults(project).get(key);
        } catch (IOException e) {
            ApplicationManager.getApplication().invokeLater(
                    () -> ErrorNotifier.notify(project, e),
                    ModalityState.any());
            return null;
        }
    }

    private String resolveProjectName(String workspaceId) {
        if (workspaceId == null) {
            return null;
        }
        return projectNameToId.entrySet().stream()
                .filter(e -> e.getValue().equals(workspaceId))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    /**
     * The last saved selection of this run configuration always wins if it is among the currently
     * available options. The optional .infisical.json is only used as a default as long as this run
     * configuration has never saved a selection of its own (e.g. newly created).
     */
    private static String pickPreselection(String fromInfisicalJson, String fromRunConfig, String[] options) {
        List<String> available = Arrays.asList(options);
        if (fromRunConfig != null && available.contains(fromRunConfig)) {
            return fromRunConfig;
        }
        if (fromInfisicalJson != null && available.contains(fromInfisicalJson)) {
            return fromInfisicalJson;
        }
        return null;
    }

    /** The preselection if there is one, else the only project when there is exactly one to choose from. */
    static String projectToSelect(String preselected, String[] options) {
        if (preselected != null) {
            return preselected;
        }
        return options.length == 1 ? options[0] : null;
    }

    private void onProjectSelected() {
        if (configuration == null) {
            return;
        }
        String selectedName = (String) projectComboBox.getSelectedItem();
        if (selectedName == null) {
            return;
        }
        ProjectId = projectNameToId.get(selectedName);
        if (ProjectId == null) {
            return;
        }
        loadEnvironments(ProjectId);
    }

    private void loadEnvironments(String projectId) {
        // No project known yet: nothing to load. Not an error - onProjectSelected() loads the
        // environments as soon as the user selects a project.
        if (configuration == null || projectId == null) {
            return;
        }
        if (!TokenManager.getInstance().isTokenValid()) {
            ErrorNotifier.notify(configuration.getProject(),ErrorNotifier.NOT_LOGGED_IN_MESSAGE);
            return;
        }
        String token = TokenManager.getInstance().getTokenFromKeypass();
        InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(configuration);

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            InfisicalHttpClient httpClient = new InfisicalHttpClient(Cache.resolveBaseUrl());
            CurrentEnviroments environmentsClient = new CurrentEnviroments(httpClient);

            EnviromentsAPICallResponse response;
            try {
                response = environmentsClient.enviroments(projectId, token);
            } catch (InfisicalHttpException e) {
                ApplicationManager.getApplication().invokeLater(
                        () -> ErrorNotifier.notify(configuration.getProject(), e),
                        ModalityState.any());
                return;
            }
            String[] fetched = response.workspace().environments().stream()
                    .map(EnvironmentEntry::slug)
                    .toArray(String[]::new);

            String defaultEnvironment = resolveInfisicalJsonValue("defaultEnvironment");

            ApplicationManager.getApplication().invokeLater(() -> {
                DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>(fetched);
                String toSelect = pickPreselection(defaultEnvironment, settings.selectedEnvironment, fetched);
                if (toSelect != null) {
                    model.setSelectedItem(toSelect);
                }
                environmentComboBox.setModel(model);
                environmentsLoaded = true;
                updateComboStates();
                loadFolders(projectId, (String) model.getSelectedItem());
            }, ModalityState.any());
        });
    }

    @Override
    protected void applyEditorTo(@NotNull RunConfigurationBase<?> configuration) throws ConfigurationException {
        InjectSecretsSettings settings = InjectSecretsSettings.getOrCreate(configuration);
        // Validate first: with an invalid path the dialog stays open and nothing is applied.
        String secretPath;
        try {
            secretPath = SecretClient.normalizeSecretPath(secretPathComboBox.getPathText());
        } catch (IllegalArgumentException e) {
            throw new ConfigurationException(e.getMessage(), "Infisical");
        }
        settings.selectedSecretPath = secretPath;
        settings.enabled = rootPanel.isVisible();
        if(environmentsLoaded) {
            settings.selectedEnvironment = (String) environmentComboBox.getSelectedItem();
        }
        if(projectsLoaded) {
            settings.selectedProject = (String) projectComboBox.getSelectedItem();
            settings.selectedProjectId = projectNameToId.get(settings.selectedProject);
        }
    }

    @Override
    protected @NotNull JComponent createEditor() {
        JPanel selectionPanel = SelectionPanel.create(projectComboBox, environmentComboBox, secretPathComboBox,
                loginButton, settingsButton, linkButton);

        // BorderLayout stretches the block to the full width (BoxLayout kept it at its preferred width).
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(selectionPanel, BorderLayout.NORTH);

        rootPanel = panel;
        return panel;
    }
}
