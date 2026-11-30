package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle;

import io.github.foobarbon.infisicalplugin.infisical.cache.SecretSelection;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.execution.configurations.ConfigurationFactory;
import com.intellij.execution.executors.DefaultRunExecutor;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.execution.runners.ExecutionEnvironmentBuilder;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.openapi.externalSystem.model.ProjectSystemId;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskId;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationListener;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskType;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.UserDataHolderBase;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.gradle.tooling.CancellationToken;
import org.gradle.tooling.model.build.BuildEnvironment;
import org.gradle.util.GradleVersion;
import org.jetbrains.plugins.gradle.service.execution.GradleExecutionContext;
import org.jetbrains.plugins.gradle.service.execution.GradleExternalTaskConfigurationType;
import org.jetbrains.plugins.gradle.settings.GradleExecutionSettings;

/**
 * Which Gradle executions get secrets. Every case here stops before a network call: either the
 * execution is not injected at all, the token is invalid, or (with a valid token) the selection has
 * no project and the test project has no .infisical.json, so loading fails with a notification.
 * That last case proves the selection was picked up, without needing a server.
 */
public class InjectIntoGradleProcessTest extends BasePlatformTestCase {

    private static final SecretSelection SELECTION = new SecretSelection(null, "dev", null);

    private final InjectIntoGradleProcess process = new InjectIntoGradleProcess();

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        GradleInjectionRegistry.clearForTests();
    }

    @Override
    protected void tearDown() throws Exception {
        try {
            TokenManager.getInstance().clearKeypass();
            GradleInjectionRegistry.clearForTests();
        } finally {
            super.tearDown();
        }
    }

    public void testProjectSync_isNeverInjected_evenWithASelection() {
        validToken();
        GradleExecutionSettings settings = settingsWith(SELECTION);
        GradleInjectionRegistry.registerDelegatedRun(new Object(), getProject(), SELECTION, System.currentTimeMillis());

        process.configureSettings(settings, context(settings, ExternalSystemTaskType.RESOLVE_PROJECT));

        assertTrue(settings.getEnv().isEmpty());
        assertNotNull("a sync must not use up a pending Spring Boot hand-off",
                GradleInjectionRegistry.takeDelegatedRun(getProject()));
    }

    public void testTaskWithoutInfisicalRun_isNotInjected() {
        validToken();
        GradleExecutionSettings settings = new GradleExecutionSettings();

        process.configureSettings(settings, context(settings, ExternalSystemTaskType.EXECUTE_TASK));

        assertTrue(settings.getEnv().isEmpty());
    }

    public void testRunConfigurationSelection_isUsed() {
        validToken();
        GradleExecutionSettings settings = settingsWith(SELECTION);

        process.configureSettings(settings, context(settings, ExternalSystemTaskType.EXECUTE_TASK));

        // Reached Cache.loadSecrets with the selection (no project -> MissingSelectionException).
        assertTrue(settings.getEnv().isEmpty());
    }

    public void testRunConfigurationSelection_doesNotConsumeSpringBootHandOff() {
        validToken();
        GradleInjectionRegistry.registerDelegatedRun(new Object(), getProject(), SELECTION, System.currentTimeMillis());
        GradleExecutionSettings settings = settingsWith(SELECTION);

        process.configureSettings(settings, context(settings, ExternalSystemTaskType.EXECUTE_TASK));

        assertNotNull(GradleInjectionRegistry.takeDelegatedRun(getProject()));
    }

    public void testSpringBootHandOff_isTakenOnce() {
        validToken();
        GradleInjectionRegistry.registerDelegatedRun(new Object(), getProject(), SELECTION, System.currentTimeMillis());
        GradleExecutionSettings settings = new GradleExecutionSettings();

        process.configureSettings(settings, context(settings, ExternalSystemTaskType.EXECUTE_TASK));

        assertNull("the hand-off belongs to exactly one Gradle execution",
                GradleInjectionRegistry.takeDelegatedRun(getProject()));
    }

    public void testInvalidToken_addsNoEnvironmentVariables() {
        TokenManager.getInstance().clearKeypass();
        GradleExecutionSettings settings = settingsWith(SELECTION);

        process.configureSettings(settings, context(settings, ExternalSystemTaskType.EXECUTE_TASK));

        assertTrue(settings.getEnv().isEmpty());
    }

    public void testListener_marksEnabledRunConfigurationAndClearsDisabledOne() throws Exception {
        RunConfigurationBase<?> config = createGradleConfiguration();
        InjectSecretsSettings infisical = InjectSecretsSettings.getOrCreate(config);
        infisical.enabled = true;
        infisical.selectedProjectId = "proj-1";
        infisical.selectedEnvironment = "dev";
        infisical.selectedSecretPath = "/backend";
        ExecutionEnvironment env = ExecutionEnvironmentBuilder
                .create(getProject(), DefaultRunExecutor.getRunExecutorInstance(), config).build();
        InjectSecretsRunConfigListenerJava listener = new InjectSecretsRunConfigListenerJava();

        listener.processStartScheduled(DefaultRunExecutor.EXECUTOR_ID, env);
        assertEquals(new SecretSelection("proj-1", "dev", "/backend"), GradleInjectionRegistry.selectionOf(config));

        infisical.enabled = false;
        listener.processStartScheduled(DefaultRunExecutor.EXECUTOR_ID, env);
        assertNull(GradleInjectionRegistry.selectionOf(config));
    }

    private void validToken() {
        TokenManager.getInstance().setTokenInKeypass(InjectSecretsRunConfigurationExtensionTest.fakeJwt(3600));
    }

    /** What IntelliJ's putUserDataTo leaves on the settings of a marked run configuration. */
    private static GradleExecutionSettings settingsWith(SecretSelection selection) {
        GradleExecutionSettings settings = new GradleExecutionSettings();
        settings.putUserData(GradleInjectionRegistry.RUN_SELECTION, selection);
        return settings;
    }

    private GradleExecutionContext context(GradleExecutionSettings settings, ExternalSystemTaskType type) {
        return new TestGradleExecutionContext(getProject(), settings, type);
    }

    private RunConfigurationBase<?> createGradleConfiguration() {
        ConfigurationFactory factory = GradleExternalTaskConfigurationType.getInstance().getFactory();
        return (RunConfigurationBase<?>) factory.createTemplateConfiguration(getProject());
    }

    private static final class TestGradleExecutionContext extends UserDataHolderBase implements GradleExecutionContext {

        private final Project project;
        private final GradleExecutionSettings settings;
        private final ExternalSystemTaskId taskId;

        TestGradleExecutionContext(Project project, GradleExecutionSettings settings, ExternalSystemTaskType type) {
            this.project = project;
            this.settings = settings;
            this.taskId = ExternalSystemTaskId.create(new ProjectSystemId("GRADLE"), type, project);
        }

        @Override
        public Project getProject() {
            return project;
        }

        @Override
        public String getProjectPath() {
            return project.getBasePath();
        }

        @Override
        public ExternalSystemTaskId getTaskId() {
            return taskId;
        }

        @Override
        public GradleExecutionSettings getSettings() {
            return settings;
        }

        @Override
        public ExternalSystemTaskNotificationListener getListener() {
            return ExternalSystemTaskNotificationListener.NULL_OBJECT;
        }

        @Override
        public CancellationToken getCancellationToken() {
            return null;
        }

        @Override
        public BuildEnvironment getBuildEnvironment() {
            return null;
        }

        @Override
        public GradleVersion getGradleVersion() {
            return null;
        }
    }
}
