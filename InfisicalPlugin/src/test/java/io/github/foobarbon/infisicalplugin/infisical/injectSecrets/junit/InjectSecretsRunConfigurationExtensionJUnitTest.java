package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.junit;

import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.InjectSecretsSettings;
import io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle.InjectSecretsRunConfigurationExtensionTest;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.execution.application.ApplicationConfigurationType;
import com.intellij.execution.configurations.ConfigurationFactory;
import com.intellij.execution.configurations.JavaParameters;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.junit.JUnitConfigurationType;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.jetbrains.plugins.gradle.service.execution.GradleExternalTaskConfigurationType;

public class InjectSecretsRunConfigurationExtensionJUnitTest extends BasePlatformTestCase {

    private final InjectSecretsRunConfigurationExtensionJUnit extension = new InjectSecretsRunConfigurationExtensionJUnit();

    @Override
    protected void tearDown() throws Exception {
        try {
            TokenManager.getInstance().clearKeypass();
        } finally {
            super.tearDown();
        }
    }

    public void testIsApplicableFor_junitConfiguration_isTrue() {
        assertTrue(extension.isApplicableFor(createJUnitConfiguration()));
    }

    public void testIsApplicableFor_otherConfigurations_isFalse() {
        ConfigurationFactory application = ApplicationConfigurationType.getInstance().getConfigurationFactories()[0];
        ConfigurationFactory gradle = GradleExternalTaskConfigurationType.getInstance().getFactory();

        assertFalse(extension.isApplicableFor((RunConfigurationBase<?>) application.createTemplateConfiguration(getProject())));
        assertFalse(extension.isApplicableFor((RunConfigurationBase<?>) gradle.createTemplateConfiguration(getProject())));
    }

    public void testIsEnabledFor_followsTheCheckbox() {
        RunConfigurationBase<?> config = createJUnitConfiguration();
        assertFalse("disabled by default", extension.isEnabledFor(config, null));

        InjectSecretsSettings.getOrCreate(config).enabled = true;

        assertTrue(extension.isEnabledFor(config, null));
    }

    public void testUpdateJavaParameters_invalidToken_doesNotTouchEnv() throws Exception {
        TokenManager.getInstance().clearKeypass();
        JavaParameters javaParameters = new JavaParameters();

        extension.updateJavaParameters(createJUnitConfiguration(), javaParameters, null);

        assertTrue(javaParameters.getEnv().isEmpty());
    }

    public void testUpdateJavaParameters_noProjectSelected_doesNotTouchEnv() throws Exception {
        TokenManager.getInstance().setTokenInKeypass(InjectSecretsRunConfigurationExtensionTest.fakeJwt(3600));
        JavaParameters javaParameters = new JavaParameters();

        extension.updateJavaParameters(createJUnitConfiguration(), javaParameters, null);

        assertTrue(javaParameters.getEnv().isEmpty());
    }

    private RunConfigurationBase<?> createJUnitConfiguration() {
        ConfigurationFactory factory = JUnitConfigurationType.getInstance().getConfigurationFactories()[0];
        return (RunConfigurationBase<?>) factory.createTemplateConfiguration(getProject());
    }
}
