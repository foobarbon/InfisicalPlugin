package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle;

import io.github.foobarbon.infisicalplugin.infisical.cache.SecretSelection;
import com.intellij.openapi.project.Project;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The Spring Boot "Run using: Gradle" hand-off: per IDE project, used once, short-lived. */
class GradleInjectionRegistryTest {

    private static final SecretSelection FIRST = new SecretSelection("proj-1", "dev", "/");
    private static final SecretSelection SECOND = new SecretSelection("proj-1", "staging", "/");

    private final Project projectA = project("A");
    private final Project projectB = project("B");

    @BeforeEach
    @AfterEach
    void reset() {
        GradleInjectionRegistry.clearForTests();
    }

    @Test
    void handOff_isTakenOnce() {
        GradleInjectionRegistry.registerDelegatedRun(new Object(), projectA, FIRST, 0);

        assertEquals(FIRST, GradleInjectionRegistry.takeDelegatedRun(projectA, 10));
        assertNull(GradleInjectionRegistry.takeDelegatedRun(projectA, 20));
    }

    @Test
    void handOff_neverCrossesIdeProjects() {
        GradleInjectionRegistry.registerDelegatedRun(new Object(), projectA, FIRST, 0);

        assertNull(GradleInjectionRegistry.takeDelegatedRun(projectB, 10));
        assertEquals(FIRST, GradleInjectionRegistry.takeDelegatedRun(projectA, 10));
    }

    @Test
    void handOffs_areTakenInStartOrder() {
        GradleInjectionRegistry.registerDelegatedRun(new Object(), projectA, FIRST, 0);
        GradleInjectionRegistry.registerDelegatedRun(new Object(), projectA, SECOND, 5);

        assertEquals(FIRST, GradleInjectionRegistry.takeDelegatedRun(projectA, 10));
        assertEquals(SECOND, GradleInjectionRegistry.takeDelegatedRun(projectA, 10));
    }

    @Test
    void unclaimedHandOff_expires() {
        GradleInjectionRegistry.registerDelegatedRun(new Object(), projectA, FIRST, 0);

        assertNull(GradleInjectionRegistry.takeDelegatedRun(projectA, GradleInjectionRegistry.DELEGATED_RUN_TTL_MS + 1));
    }

    private static Project project(String name) {
        return (Project) Proxy.newProxyInstance(
                Project.class.getClassLoader(),
                new Class<?>[]{Project.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "toString" -> "TestProject(" + name + ")";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
