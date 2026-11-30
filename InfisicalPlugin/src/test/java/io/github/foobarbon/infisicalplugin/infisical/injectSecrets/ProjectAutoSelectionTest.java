package io.github.foobarbon.infisicalplugin.infisical.injectSecrets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A single Infisical project is selected automatically, so its environments and folders load
 * without the user having to pick the only option.
 */
class ProjectAutoSelectionTest {

    @Test
    void singleProject_isSelected() {
        assertEquals("only", InjectSecretsSettingsEditor.projectToSelect(null, new String[]{"only"}));
    }

    @Test
    void severalProjects_withoutPreselection_staysEmpty() {
        assertNull(InjectSecretsSettingsEditor.projectToSelect(null, new String[]{"a", "b"}));
    }

    @Test
    void noProjects_staysEmpty() {
        assertNull(InjectSecretsSettingsEditor.projectToSelect(null, new String[0]));
    }

    @Test
    void preselection_wins() {
        assertEquals("b", InjectSecretsSettingsEditor.projectToSelect("b", new String[]{"a", "b"}));
    }
}
