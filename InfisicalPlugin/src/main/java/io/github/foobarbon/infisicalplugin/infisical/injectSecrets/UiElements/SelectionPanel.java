package io.github.foobarbon.infisicalplugin.infisical.injectSecrets.UiElements;

import com.intellij.ui.IdeBorderFactory;
import com.intellij.util.ui.GridBag;
import com.intellij.util.ui.JBUI;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.GridBagLayout;

/**
 * The titled "Infisical" group (Project / Environment / Path) shared by the run configuration editor
 * and the Nx before-launch dialog: one labeled dropdown per line, all dropdowns in one column that
 * stretches to the right edge. Stacked instead of one line, so the block never needs more width than
 * a single dropdown and does not force the dialog to grow.
 */
public final class SelectionPanel {

    // GridBagLayout never shrinks a component below its minimum size, which for a combobox is about
    // its content width; a small minimum lets the dropdowns give way in a narrow dialog.
    private static final int MIN_COMBO_WIDTH = 60;

    private SelectionPanel() {
    }

    /**
     * @param actions shown in a fourth row below the dropdowns, left-aligned with them
     *                (e.g. login button, info and settings icons)
     */
    public static JPanel create(JComboBox<?> projectComboBox, JComboBox<?> environmentComboBox,
                                JComboBox<?> secretPathComboBox, JComponent... actions) {
        JPanel panel = new JPanel(new GridBagLayout());
        // IntelliJ-style group: bold title with a separator line (as in the Settings pages), no full frame.
        panel.setBorder(IdeBorderFactory.createTitledBorder("Infisical"));

        GridBag gb = new GridBag().setDefaultInsets(JBUI.insets(2, 0, 2, 6));
        addRow(panel, gb, "Project:", projectComboBox);
        addRow(panel, gb, "Environment:", environmentComboBox);
        addRow(panel, gb, "Path:", secretPathComboBox);

        // GridBagLayout skips invisible components together with their insets, so when the login button
        // is hidden the icons move left and stay in line with the dropdowns (FlowLayout gaps or struts
        // would leave an empty gap there).
        JPanel actionsPanel = new JPanel(new GridBagLayout());
        GridBag actionsGb = new GridBag();
        for (int i = 0; i < actions.length; i++) {
            int gapAfter = i < actions.length - 1 ? JBUI.scale(8) : 0;
            actionsPanel.add(actions[i], actionsGb.next().insets(0, 0, 0, gapAfter));
        }
        panel.add(actionsPanel, gb.nextLine().next().next().insetRight(0).anchor(GridBag.WEST));
        return panel;
    }

    /** Model holding only a saved value (or nothing), shown in a dropdown before its list is loaded. */
    public static DefaultComboBoxModel<String> savedValueModel(String savedValue) {
        return savedValue != null
                ? new DefaultComboBoxModel<>(new String[]{savedValue})
                : new DefaultComboBoxModel<>();
    }

    private static void addRow(JPanel panel, GridBag gb, String label, JComboBox<?> comboBox) {
        comboBox.setMinimumSize(new Dimension(JBUI.scale(MIN_COMBO_WIDTH), comboBox.getPreferredSize().height));

        panel.add(new JLabel(label), gb.nextLine().next().anchor(GridBag.WEST));
        panel.add(comboBox, gb.next().weightx(1).fillCellHorizontally().insetRight(0));
    }
}
