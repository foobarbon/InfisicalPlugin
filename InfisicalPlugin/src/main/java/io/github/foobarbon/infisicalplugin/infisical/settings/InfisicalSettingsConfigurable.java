package io.github.foobarbon.infisicalplugin.infisical.settings;

import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.options.ShowSettingsUtil;
import com.intellij.openapi.project.Project;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.UIUtil;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Settings &gt; Tools &gt; Infisical: instance URL for Infisical Cloud (EU/US) or self-hosted.
 */
public class InfisicalSettingsConfigurable implements Configurable {

    private JBTextField baseUrlField;

    /**
     * Opens Settings &gt; Tools &gt; Infisical, e.g. from an error notification or the gear icon in the
     * run configuration, so a wrong instance URL can be fixed without searching for the page.
     */
    public static void open(@Nullable Project project) {
        ShowSettingsUtil.getInstance().showSettingsDialog(project, InfisicalSettingsConfigurable.class);
    }

    @Override
    public @Nls String getDisplayName() {
        return "Infisical";
    }

    @Override
    public @Nullable JComponent createComponent() {
        baseUrlField = new JBTextField();
        baseUrlField.getEmptyText().setText(InfisicalHttpClient.DEFAULT_BASE_URL);
        JBLabel hint = new JBLabel("e.g. https://eu.infisical.com, https://app.infisical.com or your self-hosted URL. "
                + "Changing it logs you out.");
        hint.setComponentStyle(UIUtil.ComponentStyle.SMALL);
        hint.setFontColor(UIUtil.FontColor.BRIGHTER);

        JPanel panel = FormBuilder.createFormBuilder()
                .addLabeledComponent("Infisical URL:", baseUrlField)
                .addComponentToRightColumn(hint)
                .addComponentFillVertically(new JPanel(), 0)
                .getPanel();
        reset();
        return panel;
    }

    @Override
    public boolean isModified() {
        return !baseUrlField.getText().trim().equals(InfisicalAppSettings.getInstance().getBaseUrl());
    }

    @Override
    public void apply() throws ConfigurationException {
        String normalized;
        try {
            normalized = InfisicalAppSettings.normalizeBaseUrl(baseUrlField.getText());
        } catch (IllegalArgumentException e) {
            throw new ConfigurationException(e.getMessage(), "Invalid Infisical URL");
        }

        InfisicalAppSettings settings = InfisicalAppSettings.getInstance();
        if (!normalized.equals(settings.getBaseUrl())) {
            settings.setBaseUrl(normalized);
            // The token belongs to the old instance and must not be sent to the new host.
            TokenManager.getInstance().clearKeypass();
        }
        baseUrlField.setText(normalized);
    }

    @Override
    public void reset() {
        baseUrlField.setText(InfisicalAppSettings.getInstance().getBaseUrl());
    }

    @Override
    public void disposeUIResources() {
        baseUrlField = null;
    }
}
