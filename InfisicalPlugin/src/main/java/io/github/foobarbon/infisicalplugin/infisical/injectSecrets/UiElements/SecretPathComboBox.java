package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.UiElements;

import io.github.foobarbon.infisicalplugin.infisical.cache.Cache;
import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.Folders.FolderClient;
import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.SecretClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import io.github.foobarbon.infisicalplugin.infisical.login.TokenManager;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.RowIcon;
import com.intellij.ui.SimpleListCellRenderer;
import com.intellij.util.ui.EmptyIcon;

import javax.swing.DefaultComboBoxModel;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * "Path" dropdown shared by the run configuration editor and the Nx before-launch dialog: lists all
 * folders of an environment as a tree (folder icon + name, indented per level). It is editable, so
 * a path can still be typed if the folders cannot be listed (e.g. missing permission).
 */
public class SecretPathComboBox extends ComboBox<String> {

    private static final Logger LOG = Logger.getInstance(SecretPathComboBox.class);
    /** Indent per folder level in the popup (EmptyIcon scales it for HiDPI), roughly one icon width. */
    private static final int FOLDER_INDENT = 16;

    public SecretPathComboBox() {
        super(new String[]{SecretClient.ROOT_SECRET_PATH});
        setEditable(true);
        setPrototypeDisplayValue("XXXXXXXXXXXXXXXXXX");
        // Popup shows the folder tree; the box itself shows the full path.
        setRenderer(SimpleListCellRenderer.create((label, value, index) -> {
            if (index < 0) {
                label.setText(value);
                return;
            }
            // The indent is part of the icon: the combobox popup ignores a border set on the cell.
            int depth = folderDepth(value);
            label.setIcon(depth == 0 ? AllIcons.Nodes.Folder
                    : new RowIcon(EmptyIcon.create(depth * FOLDER_INDENT, 1), AllIcons.Nodes.Folder));
            label.setText(folderName(value));
        }));
    }

    /** The path as currently shown/typed (typed text may not be committed to the model yet). */
    public String getPathText() {
        Object item = getEditor().getItem();
        return item != null ? item.toString() : "";
    }

    /** Shows the given path; null means the root "/". */
    public void setPath(String path) {
        setSelectedItem(path != null ? path : SecretClient.ROOT_SECRET_PATH);
    }

    /**
     * Fills the dropdown with all folders of the environment, in the background. The current value is
     * kept even if it is not in the list; failures are only logged and leave the dropdown as it is.
     *
     * @param stillCurrent checked on the UI thread before applying the result, so late results for a
     *                     project/environment that is no longer selected are dropped
     */
    public void loadFolders(String projectId, String environment, BooleanSupplier stillCurrent) {
        if (projectId == null || environment == null || environment.isBlank()
                || !TokenManager.getInstance().isTokenValid()) {
            return;
        }
        String token = TokenManager.getInstance().getTokenFromKeypass();

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            List<String> paths;
            try {
                paths = new FolderClient(new InfisicalHttpClient(Cache.resolveBaseUrl()))
                        .listAllPaths(projectId, environment, token);
            } catch (InfisicalHttpException e) {
                LOG.warn("Could not list Infisical folders of " + environment, e);
                return;
            }
            ApplicationManager.getApplication().invokeLater(() -> {
                if (!stillCurrent.getAsBoolean()) {
                    return;
                }
                String current = getPathText();
                setModel(new DefaultComboBoxModel<>(paths.toArray(String[]::new)));
                setPath(current.isBlank() ? null : current);
            }, ModalityState.any());
        });
    }

    /** Name shown for a folder path in the popup, e.g. "/backend/api" -> "api"; the root stays "/". */
    static String folderName(String path) {
        if (path == null || path.isBlank() || SecretClient.ROOT_SECRET_PATH.equals(path)) {
            return SecretClient.ROOT_SECRET_PATH;
        }
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** Nesting level of a folder path: "/" -> 0, "/backend" -> 1, "/backend/api" -> 2. */
    static int folderDepth(String path) {
        if (path == null || path.isBlank() || SecretClient.ROOT_SECRET_PATH.equals(path)) {
            return 0;
        }
        return (int) path.chars().filter(c -> c == '/').count();
    }
}
