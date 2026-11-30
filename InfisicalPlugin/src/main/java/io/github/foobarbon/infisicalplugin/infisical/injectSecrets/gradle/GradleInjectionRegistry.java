package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.gradle;

import io.github.foobarbon.infisicalplugin.infisical.cache.SecretSelection;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.util.UserDataHolder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tells {@link InjectIntoGradleProcess} which Gradle execution belongs to which Infisical
 * selection. The Gradle hook runs for every Gradle execution (project sync, delegated builds,
 * tool window tasks, ...) and gets no reference to a run configuration, so the selection has to
 * travel with the execution itself:
 * <ul>
 *   <li><b>Gradle run configurations:</b> {@link #markRunConfiguration} puts the selection on the
 *   run configuration as plain user data. IntelliJ copies a run configuration's user data onto the
 *   task ({@code ExternalSystemRunConfiguration.copyUserDataTo}) and from there onto the
 *   {@code GradleExecutionSettings} the hook receives ({@code AbstractExternalSystemTask.putUserDataTo};
 *   both checked in the 2025.3 bytecode). So only executions started from that run configuration
 *   see it - never a sync, a build or another IDE project.</li>
 *   <li><b>Spring Boot "Run using: Gradle":</b> IntelliJ runs it through a generated Gradle run
 *   configuration that does not carry our settings. {@link #registerDelegatedRun} hands the
 *   selection over once: the next Gradle task execution in the same IDE project takes it
 *   ({@link #takeDelegatedRun}). A Spring Boot run that starts natively instead discards it, and
 *   an unclaimed hand-off expires after {@link #DELEGATED_RUN_TTL_MS}.</li>
 * </ul>
 */
public final class GradleInjectionRegistry {

    /** Plain (not copyable) user data, so it reaches the Gradle execution settings. */
    static final Key<SecretSelection> RUN_SELECTION =
            Key.create("io.github.foobarbon.infisicalplugin.gradleRunSelection");

    static final long DELEGATED_RUN_TTL_MS = 60_000;

    // Keyed by the ExecutionEnvironment of the run (Object only so tests don't need a real one).
    private static final Map<Object, DelegatedRun> DELEGATED_RUNS = new LinkedHashMap<>();

    private record DelegatedRun(Project project, SecretSelection selection, long registeredAt) {
    }

    private GradleInjectionRegistry() {
    }

    /** Called before a Gradle run configuration starts; null clears it (Infisical disabled). */
    public static void markRunConfiguration(@NotNull RunConfigurationBase<?> config, @Nullable SecretSelection selection) {
        config.putUserData(RUN_SELECTION, selection);
    }

    /** The selection of the run configuration that started this Gradle execution, if any. */
    public static @Nullable SecretSelection selectionOf(@NotNull UserDataHolder executionSettings) {
        return executionSettings.getUserData(RUN_SELECTION);
    }

    public static void registerDelegatedRun(@NotNull ExecutionEnvironment env, @NotNull Project project,
                                            @NotNull SecretSelection selection) {
        registerDelegatedRun(env, project, selection, System.currentTimeMillis());
    }

    static synchronized void registerDelegatedRun(Object run, Project project,
                                                  SecretSelection selection, long now) {
        DELEGATED_RUNS.put(run, new DelegatedRun(project, selection, now));
    }

    /** Takes (and removes) the oldest pending delegated run of this IDE project. */
    public static @Nullable SecretSelection takeDelegatedRun(@NotNull Project project) {
        return takeDelegatedRun(project, System.currentTimeMillis());
    }

    static synchronized SecretSelection takeDelegatedRun(Project project, long now) {
        Iterator<DelegatedRun> it = DELEGATED_RUNS.values().iterator();
        while (it.hasNext()) {
            DelegatedRun run = it.next();
            if (now - run.registeredAt() > DELEGATED_RUN_TTL_MS) {
                it.remove();
            } else if (run.project() == project) {
                it.remove();
                return run.selection();
            }
        }
        return null;
    }

    static synchronized void clearForTests() {
        DELEGATED_RUNS.clear();
    }
}
