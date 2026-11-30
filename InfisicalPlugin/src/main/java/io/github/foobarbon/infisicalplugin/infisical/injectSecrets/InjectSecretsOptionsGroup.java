package io.github.foobarbon.infisicalplugin.infisical.injectSecrets;

import com.intellij.execution.ui.ExecutionUiService;
import com.intellij.openapi.options.SettingsEditor;

import java.util.List;
import java.util.function.Predicate;

/**
 * Puts the "Infisical" entry under its own section in the "Modify options" menu of a run
 * configuration. Without overriding createFragments(), the platform wraps createEditor() itself
 * with group = null (RunConfigurationExtensionsManager.createFragments, verified via javap against
 * 2025.3.5), so the entry has no section header.
 */
public final class InjectSecretsOptionsGroup {

    /** Section header shown above the "Infisical" entry in "Modify options". */
    public static final String GROUP_NAME = "Secrets Management";

    private InjectSecretsOptionsGroup() {
    }

    /**
     * Same wrapper the platform would create by default, but with {@link #GROUP_NAME} as group.
     *
     * @param selected whether the entry is ticked (i.e. Infisical is enabled for the configuration)
     */
    public static <S> List<SettingsEditor<S>> fragment(String serializationId, String title,
                                                       SettingsEditor<S> editor, Predicate<? super S> selected) {
        return List.of(ExecutionUiService.getInstance()
                .createSettingsEditorFragmentWrapper(serializationId, title, GROUP_NAME, editor, selected));
    }
}
