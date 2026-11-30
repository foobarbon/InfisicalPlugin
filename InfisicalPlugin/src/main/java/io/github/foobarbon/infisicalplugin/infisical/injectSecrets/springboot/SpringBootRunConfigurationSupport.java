package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.springboot;

import com.intellij.execution.configurations.RunConfigurationBase;

/**
 * Checks via reflection instead of a direct class reference whether a run config is a
 * Spring Boot run config. Reason: a static {@code instanceof
 * SpringBootApplicationRunConfiguration} leaves a hard reference to com.intellij.spring.boot in the
 * bytecode, which the JetBrains Marketplace verifier cannot resolve in its test image for
 * IU-253.x (even though the plugin exists in a real Ultimate installation) and therefore reports
 * as "Package not found" - that blocks the Marketplace upload, even though
 * com.intellij.spring.boot is already correctly declared as an optional dependency
 * (see plugin.xml/withSpringBoot.xml). Reflection avoids the hard bytecode reference.
 * The lookup still relies on that declaration: without it, the plugin's class loader can't see
 * the class, and the Infisical entry silently disappears from Spring Boot run configs.
 */
final class SpringBootRunConfigurationSupport {

    private static final String SPRING_BOOT_RUN_CONFIGURATION_CLASS =
            "com.intellij.spring.boot.run.SpringBootApplicationRunConfiguration";

    private SpringBootRunConfigurationSupport() {
    }

    static boolean isSpringBootRunConfiguration(RunConfigurationBase<?> configuration) {
        try {
            Class<?> springBootRunConfigurationClass = Class.forName(SPRING_BOOT_RUN_CONFIGURATION_CLASS);
            return springBootRunConfigurationClass.isInstance(configuration);
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
