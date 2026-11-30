package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.UiElements;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The Path dropdown shows each folder by name, indented by its depth. */
class SecretPathComboBoxTest {

    @Test
    void folderName_isTheLastSegment() {
        assertEquals("/", SecretPathComboBox.folderName("/"));
        assertEquals("backend", SecretPathComboBox.folderName("/backend"));
        assertEquals("api", SecretPathComboBox.folderName("/backend/api"));
    }

    @Test
    void folderDepth_countsTheLevels() {
        assertEquals(0, SecretPathComboBox.folderDepth("/"));
        assertEquals(1, SecretPathComboBox.folderDepth("/backend"));
        assertEquals(2, SecretPathComboBox.folderDepth("/backend/api"));
    }
}
