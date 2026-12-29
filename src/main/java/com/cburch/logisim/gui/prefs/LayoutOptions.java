/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.prefs;

import static com.cburch.logisim.gui.Strings.S;

import com.cburch.logisim.circuit.RadixOption;
import com.cburch.logisim.instance.StdAttr;
import com.cburch.logisim.prefs.AppPreferences;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.proj.Projects;
import com.cburch.logisim.util.TableLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.util.prefs.PreferenceChangeEvent;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.border.TitledBorder;

class LayoutOptions extends OptionsPanel {
  private static final long serialVersionUID = 1L;
  private final PrefBoolean[] checks;
  private final PrefOptionList afterAdd;
  private final PrefOptionList defaultAppearance;
  private final PrefOptionList prefPinAppearance;
  private final PrefBoolean minimapEnabled;
  private final PrefBoolean minimapAutoHideFit;
  private final PrefBoolean minimapAutoHideInactive;
  private final PrefBoolean minimapShowWires;
  private final PrefBoolean minimapSpotlight;
  private final PrefOptionList minimapMode;
  private final PrefOptionList minimapComponentStyle;
  private final JLabel minimapBoxColorLabel;
  private final ColorChooserButton minimapBoxColor;
  private final TitledBorder minimapBorder;
  private final JButton minimapReset;
  private PrefOptionList radix1;
  private PrefOptionList radix2;

  public LayoutOptions(PreferencesFrame window) {
    super(window);

    AppPreferences.getPrefs().addPreferenceChangeListener(new LayoutOptions.MyListener());

    checks =
        new PrefBoolean[] {
          new PrefBoolean(AppPreferences.AntiAliassing, S.getter("layoutAntiAliasing")),
          new PrefBoolean(AppPreferences.ATTRIBUTE_HALO, S.getter("layoutAttributeHalo")),
          new PrefBoolean(AppPreferences.COMPONENT_TIPS, S.getter("layoutShowTips")),
          new PrefBoolean(AppPreferences.MOVE_KEEP_CONNECT, S.getter("layoutMoveKeepConnect")),
          new PrefBoolean(AppPreferences.ADD_SHOW_GHOSTS, S.getter("layoutAddShowGhosts")),
          new PrefBoolean(
              AppPreferences.NAMED_CIRCUIT_BOXES_FIXED_SIZE,
              S.getter("layoutNamedCircuitBoxesFixedSize")),
          new PrefBoolean(
              AppPreferences.NEW_INPUT_OUTPUT_SHAPES, S.getter("layoutUseNewInputOutputSymbols")),
        };

    for (var i = 0; i < 2; i++) {
      final var opts = RadixOption.OPTIONS;
      final var items = new PrefOption[opts.length];
      for (var j = 0; j < RadixOption.OPTIONS.length; j++) {
        items[j] = new PrefOption(opts[j].getSaveString(), opts[j].getDisplayGetter());
      }
      if (i == 0) {
        radix1 =
            new PrefOptionList(AppPreferences.POKE_WIRE_RADIX1, S.getter("layoutRadix1"), items);
      } else {
        radix2 =
            new PrefOptionList(AppPreferences.POKE_WIRE_RADIX2, S.getter("layoutRadix2"), items);
      }
    }
    afterAdd =
        new PrefOptionList(
            AppPreferences.ADD_AFTER,
            S.getter("layoutAddAfter"),
            new PrefOption[] {
              new PrefOption(
                  AppPreferences.ADD_AFTER_UNCHANGED, S.getter("layoutAddAfterUnchanged")),
              new PrefOption(AppPreferences.ADD_AFTER_EDIT, S.getter("layoutAddAfterEdit"))
            });
    defaultAppearance =
        new PrefOptionList(
            AppPreferences.DefaultAppearance,
            S.getter("layoutDefaultAppearance"),
            new PrefOption[] {
              new PrefOption(
                  StdAttr.APPEAR_CLASSIC.toString(), StdAttr.APPEAR_CLASSIC.getDisplayGetter()),
              new PrefOption(
                  StdAttr.APPEAR_FPGA.toString(), StdAttr.APPEAR_FPGA.getDisplayGetter()),
              new PrefOption(
                  StdAttr.APPEAR_EVOLUTION.toString(), StdAttr.APPEAR_EVOLUTION.getDisplayGetter())
            });

    // How connection pins should be drawn like
    prefPinAppearance =
        new PrefOptionList(
            AppPreferences.PinAppearance,
            S.getter("layoutPinAppearance"),
            new PrefOption[] {
              new PrefOption(
                  AppPreferences.PIN_APPEAR_DOT_SMALL, S.getter("layoutPinAppearanceDotSmall")),
              new PrefOption(
                  AppPreferences.PIN_APPEAR_DOT_MEDIUM, S.getter("layoutPinAppearanceDotMedium")),
              new PrefOption(
                  AppPreferences.PIN_APPEAR_DOT_BIG, S.getter("layoutPinAppearanceDotBig")),
              new PrefOption(
                  AppPreferences.PIN_APPEAR_DOT_BIGGER, S.getter("layoutPinAppearanceDotBigger"))
            });

    minimapEnabled =
        new PrefBoolean(AppPreferences.MINIMAP_ENABLED, S.getter("layoutMinimapEnabled"));
    minimapAutoHideFit =
        new PrefBoolean(
            AppPreferences.MINIMAP_AUTO_HIDE_FIT, S.getter("layoutMinimapAutoHideFit"));
    minimapAutoHideInactive =
        new PrefBoolean(
            AppPreferences.MINIMAP_AUTO_HIDE_INACTIVE, S.getter("layoutMinimapAutoHideInactive"));
    minimapShowWires =
        new PrefBoolean(AppPreferences.MINIMAP_SHOW_WIRES, S.getter("layoutMinimapShowWires"));
    minimapSpotlight =
        new PrefBoolean(AppPreferences.MINIMAP_SPOTLIGHT, S.getter("layoutMinimapSpotlight"));
    minimapBoxColorLabel = new JLabel(S.get("layoutMinimapBoxColor"));
    minimapBoxColor = new ColorChooserButton(window, AppPreferences.MINIMAP_BOX_COLOR);
    minimapMode =
        new PrefOptionList(
            AppPreferences.MINIMAP_MODE,
            S.getter("layoutMinimapMode"),
            new PrefOption[] {
              new PrefOption(AppPreferences.MINIMAP_MODE_AUTO, S.getter("minimapModeAuto")),
              new PrefOption(AppPreferences.MINIMAP_MODE_FOLLOW, S.getter("minimapModeFollow")),
              new PrefOption(AppPreferences.MINIMAP_MODE_FREE, S.getter("minimapModeFree"))
            });
    minimapComponentStyle =
        new PrefOptionList(
            AppPreferences.MINIMAP_COMPONENT_STYLE,
            S.getter("layoutMinimapComponentStyle"),
            new PrefOption[] {
              new PrefOption(
                  AppPreferences.MINIMAP_STYLE_BOX, S.getter("minimapComponentsBox")),
              new PrefOption(
                  AppPreferences.MINIMAP_STYLE_ORIGINAL, S.getter("minimapComponentsOriginal"))
            });

    final var panel = new JPanel(new TableLayout(2));
    panel.add(defaultAppearance.getJLabel());
    panel.add(defaultAppearance.getJComboBox());
    panel.add(afterAdd.getJLabel());
    panel.add(afterAdd.getJComboBox());
    panel.add(radix1.getJLabel());
    panel.add(radix1.getJComboBox());
    panel.add(radix2.getJLabel());
    panel.add(radix2.getJComboBox());
    panel.add(prefPinAppearance.getJLabel());
    panel.add(prefPinAppearance.getJComboBox());

    final var indent = BorderFactory.createEmptyBorder(0, 20, 0, 0);
    minimapAutoHideFit.setBorder(indent);
    minimapAutoHideInactive.setBorder(indent);
    minimapShowWires.setBorder(indent);
    minimapSpotlight.setBorder(indent);

    final var labelPad = BorderFactory.createEmptyBorder(0, 0, 0, 8);
    minimapMode.getJLabel().setBorder(labelPad);
    minimapComponentStyle.getJLabel().setBorder(labelPad);
    minimapBoxColorLabel.setBorder(labelPad);

    final var minimapDropdowns = new JPanel(new TableLayout(2));
    minimapDropdowns.setBorder(BorderFactory.createEmptyBorder(4, 20, 0, 0));
    minimapDropdowns.add(minimapMode.getJLabel());
    minimapDropdowns.add(minimapMode.getJComboBox());
    minimapDropdowns.add(minimapComponentStyle.getJLabel());
    minimapDropdowns.add(minimapComponentStyle.getJComboBox());
    minimapDropdowns.add(minimapBoxColorLabel);
    minimapDropdowns.add(minimapBoxColor);

    minimapBorder = BorderFactory.createTitledBorder(S.get("layoutMinimapSection"));
    final var minimapPanel = new JPanel();
    minimapPanel.setLayout(new BoxLayout(minimapPanel, BoxLayout.Y_AXIS));
    minimapPanel.setBorder(minimapBorder);
    minimapEnabled.setAlignmentX(Component.LEFT_ALIGNMENT);
    minimapAutoHideFit.setAlignmentX(Component.LEFT_ALIGNMENT);
    minimapAutoHideInactive.setAlignmentX(Component.LEFT_ALIGNMENT);
    minimapShowWires.setAlignmentX(Component.LEFT_ALIGNMENT);
    minimapSpotlight.setAlignmentX(Component.LEFT_ALIGNMENT);
    minimapDropdowns.setAlignmentX(Component.LEFT_ALIGNMENT);
    minimapReset = new JButton(S.get("layoutMinimapReset"));
    minimapReset.setAlignmentX(Component.LEFT_ALIGNMENT);
    minimapReset.addActionListener(
        e -> {
          AppPreferences.MINIMAP_ENABLED.set(true);
          AppPreferences.MINIMAP_AUTO_HIDE_FIT.set(true);
          AppPreferences.MINIMAP_AUTO_HIDE_INACTIVE.set(false);
          AppPreferences.MINIMAP_SHOW_WIRES.set(true);
          AppPreferences.MINIMAP_SPOTLIGHT.set(true);
          AppPreferences.MINIMAP_MODE.set(AppPreferences.MINIMAP_MODE_AUTO);
          AppPreferences.MINIMAP_COMPONENT_STYLE.set(AppPreferences.MINIMAP_STYLE_BOX);
          AppPreferences.MINIMAP_BOX_COLOR.set(0x0078D7);
        });

    final var resetRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    resetRow.setAlignmentX(Component.LEFT_ALIGNMENT);
    resetRow.add(minimapReset);

    minimapPanel.add(minimapEnabled);
    minimapPanel.add(minimapAutoHideFit);
    minimapPanel.add(minimapAutoHideInactive);
    minimapPanel.add(minimapShowWires);
    minimapPanel.add(minimapSpotlight);
    minimapPanel.add(minimapDropdowns);
    minimapPanel.add(Box.createVerticalStrut(4));
    minimapPanel.add(resetRow);

    setLayout(new TableLayout(1));
    for (final var check : checks) {
      add(check);
    }
    add(panel);
    add(Box.createVerticalStrut(8));
    add(new JSeparator());
    add(Box.createVerticalStrut(8));
    add(minimapPanel);
    updateMinimapControlsEnabled();
  }

  @Override
  public String getHelpText() {
    return S.get("layoutHelp");
  }

  @Override
  public String getTitle() {
    return S.get("layoutTitle");
  }

  private void updateMinimapControlsEnabled() {
    final var enabled = AppPreferences.MINIMAP_ENABLED.getBoolean();
    minimapAutoHideFit.setEnabled(enabled);
    minimapAutoHideInactive.setEnabled(enabled);
    minimapShowWires.setEnabled(enabled);
    minimapSpotlight.setEnabled(enabled);
    minimapMode.getJLabel().setEnabled(enabled);
    minimapMode.getJComboBox().setEnabled(enabled);
    minimapComponentStyle.getJLabel().setEnabled(enabled);
    minimapComponentStyle.getJComboBox().setEnabled(enabled);
    final var boxColorEnabled =
        enabled
            && AppPreferences.MINIMAP_STYLE_BOX.equals(
                AppPreferences.MINIMAP_COMPONENT_STYLE.get());
    minimapBoxColorLabel.setEnabled(boxColorEnabled);
    minimapBoxColor.setEnabled(boxColorEnabled);
  }

  @Override
  public void localeChanged() {
    for (final var check : checks) {
      check.localeChanged();
    }
    minimapBorder.setTitle(S.get("layoutMinimapSection"));
    minimapReset.setText(S.get("layoutMinimapReset"));
    minimapEnabled.localeChanged();
    minimapAutoHideFit.localeChanged();
    minimapAutoHideInactive.localeChanged();
    minimapShowWires.localeChanged();
    minimapSpotlight.localeChanged();
    minimapMode.localeChanged();
    minimapComponentStyle.localeChanged();
    minimapBoxColorLabel.setText(S.get("layoutMinimapBoxColor"));
    radix1.localeChanged();
    radix2.localeChanged();
    afterAdd.localeChanged();
    defaultAppearance.localeChanged();
  }

  private class MyListener implements PreferenceChangeListener {
    @Override
    public void preferenceChange(PreferenceChangeEvent evt) {
      if (evt.getKey().equals(AppPreferences.MINIMAP_ENABLED.getIdentifier())
          || evt.getKey().equals(AppPreferences.MINIMAP_COMPONENT_STYLE.getIdentifier())) {
        updateMinimapControlsEnabled();
      }
      final var update = evt.getKey().equals(AppPreferences.PinAppearance.getIdentifier());
      if (update) {
        for (Project proj : Projects.getOpenProjects()) proj.getFrame().repaint();
      }
    }
  }
}
