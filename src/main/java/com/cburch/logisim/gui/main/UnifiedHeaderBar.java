/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.main;

import com.cburch.logisim.circuit.Simulator;
import com.cburch.logisim.circuit.SubcircuitFactory;
import com.cburch.logisim.file.LibraryEvent;
import com.cburch.logisim.file.LibraryListener;
import com.cburch.logisim.file.LogisimFile;
import static com.cburch.logisim.gui.Strings.S;
import com.cburch.logisim.gui.generic.ProjectExplorer;
import com.cburch.logisim.gui.generic.ZoomModel;
import com.cburch.logisim.gui.icons.symbolic.ChevronDownIcon;
import com.cburch.logisim.gui.icons.symbolic.NewFileIcon;
import com.cburch.logisim.gui.icons.symbolic.OpenFileIcon;
import com.cburch.logisim.gui.icons.symbolic.PauseIcon;
import com.cburch.logisim.gui.icons.symbolic.PlayIcon;
import com.cburch.logisim.gui.icons.symbolic.RedoIcon;
import com.cburch.logisim.gui.icons.symbolic.ResetIcon;
import com.cburch.logisim.gui.icons.symbolic.SaveIcon;
import com.cburch.logisim.gui.icons.symbolic.SidebarToggleIcon;
import com.cburch.logisim.gui.icons.symbolic.StepIcon;
import com.cburch.logisim.gui.icons.symbolic.TickFullIcon;
import com.cburch.logisim.gui.icons.symbolic.TickHalfIcon;
import com.cburch.logisim.gui.icons.symbolic.UndoIcon;
import com.cburch.logisim.gui.icons.symbolic.VectorBaseIcon;
import com.cburch.logisim.gui.icons.symbolic.ZoomInIcon;
import com.cburch.logisim.gui.icons.symbolic.ZoomOutIcon;
import com.cburch.logisim.gui.menu.MenuSimulate;
import com.cburch.logisim.prefs.AppPreferences;
import com.cburch.logisim.prefs.PrefMonitorKeyStroke;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.proj.ProjectActions;
import com.cburch.logisim.proj.ProjectEvent;
import com.cburch.logisim.proj.ProjectListener;
import com.cburch.logisim.util.FontUtil;
import com.cburch.logisim.util.LocaleListener;
import com.cburch.logisim.util.LocaleManager;
import com.cburch.logisim.vhdl.base.VhdlEntity;
import com.formdev.flatlaf.FlatClientProperties;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.beans.PropertyChangeListener;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Unified HeaderBar for Logisim-Evolution.
 * Unified control panel for workspace state, simulation, zoom, and navigation.
 */
public class UnifiedHeaderBar extends JPanel implements LocaleListener, ProjectListener, LibraryListener {

  private static final Color COLOR_RUNNING = new Color(51, 209, 122); // #33d17a
  private static final Color COLOR_PAUSED_DARK = new Color(229, 165, 10); // Amber
  private static final Color COLOR_PAUSED_LIGHT = new Color(184, 125, 0); // Contrast amber on white
  private static final Color COLOR_HALTED = new Color(246, 97, 81); // #f66151

  private final Frame frame;
  private final Project project;
  private Simulator.StatusListener simListener;
  private LogisimFile listenedFile;
  private ZoomModel activeZoomModel;
  private PropertyChangeListener zoomListener;
  private PropertyChangeListener editorViewListener;

  private static final int SIM_ICON_SIZE = 18;

  // Icons
  private final PlayIcon playIcon = new PlayIcon(SIM_ICON_SIZE);
  private final PauseIcon pauseIcon = new PauseIcon(SIM_ICON_SIZE);

  // Left Controls
  private JButton sidebarButton;
  private JButton newButton;
  private JButton openButton;
  private JButton saveButton;
  private JButton undoButton;
  private JButton redoButton;

  // Center Controls
  private JPanel centerPanel;
  private JButton circuitPickerButton;

  // Right Controls
  private JPanel leftPanel;
  private JPanel rightPanel;
  private JPanel pickerSeparator;
  private JPanel toolbarSeparator;
  private JLabel simStatusLabel;
  private JToggleButton playPauseButton;
  private JButton stepButton;
  private JButton tickHalfButton;
  private JButton tickFullButton;
  private JButton freqButton;
  private JButton zoomOutButton;
  private JButton zoomButton;
  private JButton zoomInButton;

  public UnifiedHeaderBar(Frame frame, Project project) {
    super(null); // Custom header bar layout manager
    setLayout(new HeaderBarLayout());
    this.frame = frame;
    this.project = project;

    initComponents();
    initStyle();
    attachListeners();
    updateState();
    LocaleManager.addLocaleListener(this);

    addComponentListener(new ComponentAdapter() {
      @Override
      public void componentResized(ComponentEvent e) {
        handleResponsiveLayout();
      }
    });
  }

  private void initStyle() {
    Color bg = UIManager.getColor("Surface.chrome");
    if (bg == null) {
      bg = UIManager.getColor("Chrome.barBackground");
    }
    if (bg == null) {
      bg = AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get()) ? new Color(0x30, 0x33, 0x38) : new Color(0xE6, 0xE9, 0xEE);
    }
    setBackground(bg);
    Color borderColor = UIManager.getColor("Surface.borderStrong");
    if (borderColor == null) {
      borderColor = UIManager.getColor("Chrome.borderColor");
    }
    if (borderColor == null) {
      borderColor = AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get()) ? new Color(0x4D, 0x51, 0x5A) : new Color(0xC4, 0xC8, 0xD0);
    }
    setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, borderColor),
        BorderFactory.createEmptyBorder(4, 10, 4, 110)));
  }

  private void initComponents() {
    // -------------------------------------------------------------------------
    // LEFT: Sidebar toggle | New / Open / Save | Undo / Redo
    // -------------------------------------------------------------------------
    leftPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, AppPreferences.getScaled(3), 0));
    leftPanel.setOpaque(false);

    sidebarButton = createFlatButton(new SidebarToggleIcon(), S.get("headerToggleSidebar"));
    sidebarButton.addActionListener(e -> frame.toggleSidebar());

    newButton = createFlatButton(new NewFileIcon(), S.get("fileNewItem"));
    newButton.addActionListener(e -> ProjectActions.doNew(project));

    openButton = createFlatButton(new OpenFileIcon(), S.get("fileOpenItem"));
    openButton.addActionListener(e -> {
      final var newProj = ProjectActions.doOpen(frame, project);
      if (newProj != null && project != null && project.isBlank()) {
        ProjectActions.doClose(project);
      }
    });

    saveButton = createFlatButton(new SaveIcon(), S.get("fileSaveItem"));
    saveButton.addActionListener(e -> {
      if (project != null) {
        ProjectActions.doSave(project);
      }
    });

    undoButton = createFlatButton(new UndoIcon(), S.get("editCantUndoItem") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_EDIT_UNDO).getDisplayString() + ")");
    undoButton.addActionListener(e -> {
      if (project != null)
        project.undoAction();
    });

    redoButton = createFlatButton(new RedoIcon(), S.get("editCantRedoItem") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_EDIT_REDO).getDisplayString() + ")");
    redoButton.addActionListener(e -> {
      if (project != null)
        project.redoAction();
    });

    leftPanel.add(sidebarButton);
    leftPanel.add(Box.createHorizontalStrut(AppPreferences.getScaled(6)));
    leftPanel.add(createVerticalSeparator());
    leftPanel.add(Box.createHorizontalStrut(AppPreferences.getScaled(6)));
    leftPanel.add(newButton);
    leftPanel.add(openButton);
    leftPanel.add(saveButton);
    leftPanel.add(Box.createHorizontalStrut(AppPreferences.getScaled(6)));
    leftPanel.add(createVerticalSeparator());
    leftPanel.add(Box.createHorizontalStrut(AppPreferences.getScaled(6)));
    leftPanel.add(undoButton);
    leftPanel.add(redoButton);
    add(leftPanel);

    // -------------------------------------------------------------------------
    // CENTER: Docked Toolbar or Centered Circuit Switcher
    // -------------------------------------------------------------------------
    centerPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
    centerPanel.setOpaque(false);

    circuitPickerButton = new JButton("main", new ChevronDownIcon()) {
      @Override
      protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (project != null && project.isFileDirty()) {
          final var g2 = (Graphics2D) g.create();
          g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
          Color warn = UIManager.getColor("Chrome.warning");
          if (warn == null) {
            warn = AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get()) ? new Color(0xE5, 0xA5, 0x0A) : new Color(0xB8, 0x7D, 0x00);
          }
          g2.setColor(warn);
          int dotSize = AppPreferences.getScaled(6);
          Insets insets = getInsets();
          int textW = getFontMetrics(getFont()).stringWidth(getText());
          int x = (insets != null ? insets.left : 0) + textW + AppPreferences.getScaled(4);
          int y = (getHeight() - dotSize) / 2;
          g2.fillOval(x, y, dotSize, dotSize);
          g2.dispose();
        }
      }
    };
    circuitPickerButton.setFont(circuitPickerButton.getFont().deriveFont(Font.BOLD, AppPreferences.getScaled(13)));
    circuitPickerButton.setHorizontalTextPosition(SwingConstants.LEFT);
    circuitPickerButton.setIconTextGap(AppPreferences.getScaled(14));
    circuitPickerButton.putClientProperty(FlatClientProperties.STYLE,
        "arc: 6; margin: 3,12,3,8; borderWidth: 1; borderColor: $Component.borderColor; background: $Group.background;");
    circuitPickerButton.addActionListener(e -> showCircuitMenu(circuitPickerButton));

    leftPanel.add(Box.createHorizontalStrut(AppPreferences.getScaled(6)));
    pickerSeparator = createVerticalSeparator();
    pickerSeparator.setVisible(false);
    leftPanel.add(pickerSeparator);
    leftPanel.add(Box.createHorizontalStrut(AppPreferences.getScaled(6)));
    leftPanel.add(Box.createHorizontalStrut(AppPreferences.getScaled(6)));
    toolbarSeparator = createVerticalSeparator();
    toolbarSeparator.setVisible(false);
    leftPanel.add(toolbarSeparator);
    centerPanel.add(circuitPickerButton);
    add(centerPanel);

    // -------------------------------------------------------------------------
    // RIGHT: Simulation Controls, Frequency, and Zoom Controls
    // -------------------------------------------------------------------------
    rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    rightPanel.setOpaque(false);

    // Simulation controls container
    JPanel simPill = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
    simPill.setOpaque(false);
    simPill.putClientProperty(FlatClientProperties.STYLE,
        "arc: 6; background: $Group.background; border: 1,1,1,1,$Component.borderColor,1,6;");

    simStatusLabel = new JLabel();
    final var font = simStatusLabel.getFont().deriveFont(Font.BOLD, (float) AppPreferences.getScaled(11));
    simStatusLabel.setFont(font);
    simStatusLabel.setText(FontUtil.getDisplayableString(font, ProjectExplorer.CURRENT_VIEW_SUFFIX_UNICODE, ProjectExplorer.CURRENT_VIEW_SUFFIX) + " " + S.get("headerSimPaused"));
    simStatusLabel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 4));
    simStatusLabel.setForeground(getPausedColor());

    playIcon.setColor(COLOR_RUNNING);
    pauseIcon.setColor(COLOR_HALTED);

    playPauseButton = new JToggleButton(playIcon);
    stylePillItem(playPauseButton);
    playPauseButton.setToolTipText(S.get("headerSimAutoTickRun") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_TICK_ENABLED).getDisplayString() + ")");
    playPauseButton.addActionListener(e -> {
      Simulator sim = project.getSimulator();
      if (sim != null) {
        sim.setAutoTicking(!sim.isAutoTicking());
        updateSimControls();
      }
    });

    stepButton = new JButton(new StepIcon(SIM_ICON_SIZE));
    stylePillItem(stepButton);
    stepButton.setToolTipText(S.get("simulateStepTip") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_STEP).getDisplayString() + ")");
    stepButton.addActionListener(e -> {
      Simulator sim = project.getSimulator();
      if (sim != null)
        sim.step();
    });

    tickHalfButton = new JButton(new TickHalfIcon(SIM_ICON_SIZE));
    stylePillItem(tickHalfButton);
    tickHalfButton.setToolTipText(S.get("simulateTickHalfTip") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_TICK_HALF).getDisplayString() + ")");
    tickHalfButton.addActionListener(e -> {
      Simulator sim = project.getSimulator();
      if (sim != null)
        sim.tick(1);
    });

    tickFullButton = new JButton(new TickFullIcon(SIM_ICON_SIZE));
    stylePillItem(tickFullButton);
    tickFullButton.setToolTipText(S.get("simulateTickFullTip") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_TICK_FULL).getDisplayString() + ")");
    tickFullButton.addActionListener(e -> {
      Simulator sim = project.getSimulator();
      if (sim != null)
        sim.tick(2);
    });

    freqButton = new JButton(MenuSimulate.getTickFrequencyString(AppPreferences.TICK_FREQUENCY.get()), new ChevronDownIcon());
    freqButton.setHorizontalTextPosition(SwingConstants.LEFT);
    stylePillItem(freqButton);
    freqButton.setToolTipText(S.get("simulateTickFreqMenu"));
    freqButton.addActionListener(e -> showFrequencyMenu(freqButton));

    simPill.add(simStatusLabel);
    simPill.add(playPauseButton);
    simPill.add(stepButton);
    simPill.add(tickHalfButton);
    simPill.add(tickFullButton);
    simPill.add(freqButton);

    // Zoom controls container
    JPanel zoomPill = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
    zoomPill.setOpaque(false);
    zoomPill.putClientProperty(FlatClientProperties.STYLE,
        "arc: 6; background: $Group.background; border: 1,1,1,1,$Component.borderColor,1,6;");

    zoomOutButton = new JButton(new ZoomOutIcon(14));
    stylePillItem(zoomOutButton);
    zoomOutButton.setToolTipText(S.get("headerZoomOut"));
    zoomOutButton.addActionListener(e -> stepZoom(false));

    zoomButton = new JButton("100%", new ChevronDownIcon());
    zoomButton.setHorizontalTextPosition(SwingConstants.LEFT);
    stylePillItem(zoomButton);
    zoomButton.setToolTipText(S.get("windowToolbarZoomfactor"));
    zoomButton.addActionListener(e -> showZoomMenu(zoomButton));

    zoomInButton = new JButton(new ZoomInIcon(14));
    stylePillItem(zoomInButton);
    zoomInButton.setToolTipText(S.get("headerZoomIn"));
    zoomInButton.addActionListener(e -> stepZoom(true));

    zoomPill.add(zoomOutButton);
    zoomPill.add(zoomButton);
    zoomPill.add(zoomInButton);

    rightPanel.add(simPill);
    rightPanel.add(zoomPill);
    add(rightPanel);
  }

  private Color getPausedColor() {
    return AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get()) ? COLOR_PAUSED_DARK : COLOR_PAUSED_LIGHT;
  }

  private JButton createFlatButton(VectorBaseIcon icon, String tooltip) {
    JButton btn = new JButton(icon);
    btn.setToolTipText(tooltip);
    btn.putClientProperty(
        FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
    btn.putClientProperty(FlatClientProperties.STYLE, "margin: 3,4,3,4;");
    return btn;
  }

  private JPanel createVerticalSeparator() {
    final var sep = new JPanel() {
      @Override
      protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        g.setColor(
            AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get())
                ? new Color(0x6E, 0x73, 0x7B)
                : new Color(0x9A, 0xA0, 0xA8));
        final int x = getWidth() / 2;
        g.drawLine(x, 0, x, getHeight() - 1);
      }
    };
    sep.setOpaque(false);
    sep.setPreferredSize(new Dimension(AppPreferences.getScaled(4), AppPreferences.getScaled(18)));
    return sep;
  }

  private void stylePillItem(JButton btn) {
    btn.putClientProperty(FlatClientProperties.STYLE,
        "arc: 4; borderWidth: 0; background: null; margin: 4,8,4,8;");
  }

  private void stylePillItem(JToggleButton btn) {
    btn.putClientProperty(FlatClientProperties.STYLE,
        "arc: 4; borderWidth: 0; background: null; margin: 4,8,4,8;");
  }

  private void handleResponsiveLayout() {
    int w = getWidth();
    if (w < 820) {
      simStatusLabel.setText(FontUtil.getDisplayableString(simStatusLabel.getFont(), ProjectExplorer.CURRENT_VIEW_SUFFIX_UNICODE, ProjectExplorer.CURRENT_VIEW_SUFFIX));
      freqButton.setText("");
    } else {
      updateSimControls();
    }
  }

  private void attachListeners() {
    Simulator sim = project.getSimulator();
    if (sim != null) {
      simListener = new Simulator.StatusListener() {
        @Override
        public void simulatorReset(Simulator.Event e) {
          SwingUtilities.invokeLater(UnifiedHeaderBar.this::updateSimControls);
        }

        @Override
        public void simulatorStateChanged(Simulator.Event e) {
          SwingUtilities.invokeLater(UnifiedHeaderBar.this::updateSimControls);
        }
      };
      sim.addSimulatorListener(simListener);
    }

    project.addProjectListener(this);
    attachFileListener(project.getLogisimFile());

    if (frame != null) {
      zoomListener =
          e -> {
            if (activeZoomModel != null) {
              setZoomText(Math.round(activeZoomModel.getZoomFactor() * 100) + "%");
            }
          };
      editorViewListener = e -> rebindZoomModel();
      frame.addPropertyChangeListener(Frame.EDITOR_VIEW, editorViewListener);
      rebindZoomModel();
    }
  }

  private void rebindZoomModel() {
    final var nextModel = frame != null ? frame.getActiveZoomModel() : null;
    if (activeZoomModel != nextModel) {
      if (activeZoomModel != null && zoomListener != null) {
        activeZoomModel.removePropertyChangeListener(ZoomModel.ZOOM, zoomListener);
      }
      activeZoomModel = nextModel;
      if (activeZoomModel != null && zoomListener != null) {
        activeZoomModel.addPropertyChangeListener(ZoomModel.ZOOM, zoomListener);
      }
    }
    final boolean zoomEnabled = activeZoomModel != null;
    if (zoomOutButton != null) {
      zoomOutButton.setEnabled(zoomEnabled);
    }
    if (zoomButton != null) {
      zoomButton.setEnabled(zoomEnabled);
    }
    if (zoomInButton != null) {
      zoomInButton.setEnabled(zoomEnabled);
    }
    if (activeZoomModel != null) {
      setZoomText(Math.round(activeZoomModel.getZoomFactor() * 100) + "%");
    }
  }

  public void dispose() {
    LocaleManager.removeLocaleListener(this);
    if (activeZoomModel != null && zoomListener != null) {
      activeZoomModel.removePropertyChangeListener(ZoomModel.ZOOM, zoomListener);
      activeZoomModel = null;
    }
    if (frame != null && editorViewListener != null) {
      frame.removePropertyChangeListener(Frame.EDITOR_VIEW, editorViewListener);
    }
    if (project != null) {
      project.removeProjectListener(this);
      attachFileListener(null);
      final var sim = project.getSimulator();
      if (sim != null && simListener != null) {
        sim.removeSimulatorListener(simListener);
      }
    }
  }

  public void updateState() {
    updateTitle();
    updateSimControls();
    updateUndoRedo();
    rebindZoomModel();
  }

  public void updateTitle() {
    if (circuitPickerButton == null || project == null)
      return;
    final var circ = project.getCurrentCircuit();
    final var hdl = project.getCurrentHdl();
    final var name = circ != null ? circ.getName() : hdl != null ? hdl.getName() : "main";
    circuitPickerButton.setText(name);
    circuitPickerButton.repaint();
  }

  public void updateSimControls() {
    if (playPauseButton == null || project == null)
      return;
    final var sim = project.getSimulator();
    final var canSimulate = sim != null && project.getCircuitState() != null;
    simStatusLabel.setEnabled(canSimulate);
    playPauseButton.setEnabled(canSimulate);
    stepButton.setEnabled(canSimulate);
    tickHalfButton.setEnabled(canSimulate);
    tickFullButton.setEnabled(canSimulate);
    freqButton.setEnabled(canSimulate);
    if (sim != null) {
      boolean ticking = sim.isAutoTicking();
      boolean oscillating = sim.isOscillating();

      playPauseButton.setSelected(ticking);
      if (ticking) {
        pauseIcon.setColor(COLOR_HALTED);
        playPauseButton.setIcon(pauseIcon);
        playPauseButton.setToolTipText(S.get("headerSimAutoTickPause") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_TICK_ENABLED).getDisplayString() + ")");
      } else {
        playIcon.setColor(COLOR_RUNNING);
        playPauseButton.setIcon(playIcon);
        playPauseButton.setToolTipText(S.get("headerSimAutoTickRun") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_TICK_ENABLED).getDisplayString() + ")");
      }

      final var runningString = FontUtil.getDisplayableString(simStatusLabel.getFont(), ProjectExplorer.CURRENT_VIEW_SUFFIX_UNICODE, ProjectExplorer.CURRENT_VIEW_SUFFIX);
      final var detailedMsg = sim.getSingleStepMessage();
      if (oscillating) {
        simStatusLabel.setText(getWidth() < 820 ? runningString : runningString + " " + S.get("headerSimOscillating"));
        simStatusLabel.setForeground(COLOR_HALTED);
        simStatusLabel.setToolTipText(detailedMsg.isEmpty() ? S.get("headerSimOscillationDetected") : detailedMsg);
      } else if (ticking) {
        simStatusLabel.setText(getWidth() < 820 ? runningString : runningString + " " + S.get("headerSimRunning"));
        simStatusLabel.setForeground(COLOR_RUNNING);
        simStatusLabel.setToolTipText(S.get("headerSimRunningTip"));
      } else {
        simStatusLabel.setText(getWidth() < 820 ? runningString : runningString + " " + S.get("headerSimPaused"));
        simStatusLabel.setForeground(getPausedColor());
        simStatusLabel.setToolTipText(detailedMsg.isEmpty() ? S.get("headerSimPausedTip") : detailedMsg);
      }

      if (getWidth() >= 820) {
        freqButton.setText(MenuSimulate.getTickFrequencyString(sim.getTickFrequency()));
      }
    }
  }

  public void updateUndoRedo() {
    if (saveButton != null) {
      saveButton.setEnabled(project != null && project.isFileDirty());
    }
    if (undoButton == null || redoButton == null || project == null)
      return;
    final var last = project.getLastAction();
    final boolean canUndo = (last != null);
    undoButton.setEnabled(canUndo);
    if (canUndo) {
      undoButton.setToolTipText(S.get("editUndoItem", last.getName()) + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_EDIT_UNDO).getDisplayString() + ")");
    } else {
      undoButton.setToolTipText(S.get("editCantUndoItem") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_EDIT_UNDO).getDisplayString() + ")");
    }

    final var next = project.getCanRedo() ? project.getLastRedoAction() : null;
    final boolean canRedo = (next != null);
    redoButton.setEnabled(canRedo);
    if (canRedo) {
      redoButton.setToolTipText(S.get("editRedoItem", next.getName()) + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_EDIT_REDO).getDisplayString() + ")");
    } else {
      redoButton.setToolTipText(S.get("editCantRedoItem") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_EDIT_REDO).getDisplayString() + ")");
    }
  }

  public void setZoomText(String text) {
    zoomButton.setText(text);
  }

  private void stepZoom(boolean zoomIn) {
    final var model = frame.getActiveZoomModel();
    if (model == null) return;
    final var zoom = model.getZoomFactor();
    final var choices = model.getZoomOptions();
    if (zoomIn) {
      final var factor = zoom * 100.0 * 1.001;
      for (final var choice : choices) {
        if (choice > factor) {
          model.setZoomFactor(choice / 100.0);
          break;
        }
      }
    } else {
      final var factor = zoom * 100.0 * 0.999;
      for (var i = choices.size() - 1; i >= 0; i--) {
        if (choices.get(i) < factor) {
          model.setZoomFactor(choices.get(i) / 100.0);
          break;
        }
      }
    }
    setZoomText(Math.round(model.getZoomFactor() * 100) + "%");
  }

  // ---------------------------------------------------------------------------
  // Dropdown Popups
  // ---------------------------------------------------------------------------
  private void showCircuitMenu(JButton parent) {
    final JPopupMenu menu = new JPopupMenu();
    for (final var tool : project.getLogisimFile().getTools()) {
      final var fact = tool.getFactory();
      if (fact instanceof final SubcircuitFactory factory) {
        final var circ = factory.getSubcircuit();
        final JMenuItem item = new JMenuItem(circ.getName());
        if (project.getCurrentCircuit() == circ) {
          item.setFont(item.getFont().deriveFont(Font.BOLD));
        }
        item.addActionListener(e -> project.setCurrentCircuit(circ));
        menu.add(item);
      } else if (fact instanceof final VhdlEntity vhdl) {
        final var hdl = vhdl.getContent();
        final JMenuItem item = new JMenuItem(hdl.getName());
        if (project.getCurrentHdl() == hdl) {
          item.setFont(item.getFont().deriveFont(Font.BOLD));
        }
        item.addActionListener(e -> project.setCurrentHdlModel(hdl));
        menu.add(item);
      }
    }
    menu.show(parent, 0, parent.getHeight() + 2);
  }

  private void showFrequencyMenu(JButton parent) {
    JPopupMenu menu = new JPopupMenu();
    Simulator sim = project.getSimulator();
    if (sim == null)
      return;

    // Clock Control Actions
    JMenuItem resetItem = new JMenuItem(S.get("simulateResetItem") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_RESET).getDisplayString() + ")", new ResetIcon());
    resetItem.addActionListener(e -> {
      sim.reset();
      updateSimControls();
    });
    menu.add(resetItem);

    JCheckBoxMenuItem autoTickItem = new JCheckBoxMenuItem(S.get("simulateTickItem") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_TICK_ENABLED).getDisplayString() + ")", sim.isAutoTicking());
    autoTickItem.addActionListener(e -> {
      sim.setAutoTicking(!sim.isAutoTicking());
      updateSimControls();
    });
    menu.add(autoTickItem);

    menu.add(new JSeparator());

    // Frequency Presets
    final var currentHz = sim.getTickFrequency();
    final var freqStrs = MenuSimulate.getTickFrequencyStrings();

    for (int i = 0; i < MenuSimulate.SUPPORTED_TICK_FREQUENCIES.length; i++) {
      final var hz = MenuSimulate.SUPPORTED_TICK_FREQUENCIES[i];
      final var freqStr = freqStrs.get(i);
      JCheckBoxMenuItem item = new JCheckBoxMenuItem(freqStr, Math.abs(currentHz - hz) < 0.01);
      item.addActionListener(e -> {
        sim.setTickFrequency(hz);
        updateSimControls();
      });
      menu.add(item);
    }

    menu.show(parent, 0, parent.getHeight() + 2);
  }

  private void showZoomMenu(JButton parent) {
    JPopupMenu popover = new JPopupMenu();
    popover.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor"), 1),
        BorderFactory.createEmptyBorder(6, 8, 6, 8)));

    JPanel panel = new JPanel();
    panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
    panel.setOpaque(false);

    // Top: Editable Percentage Field
    JPanel topRow = new JPanel(new BorderLayout(6, 0));
    topRow.setOpaque(false);
    JLabel zoomLabel = new JLabel(S.get("headerZoomLabel"));
    zoomLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground;");

    double curFactor =
        (frame.getActiveZoomModel() != null) ? frame.getActiveZoomModel().getZoomFactor() : 1.0;
    int curPercent = Math.min(1000, Math.max(5, (int) Math.round(curFactor * 100.0)));

    JSpinner percentSpinner = new JSpinner(new SpinnerNumberModel(curPercent, 5, 1000, 5));
    JSpinner.NumberEditor spinnerEditor = new JSpinner.NumberEditor(percentSpinner, "#");
    percentSpinner.setEditor(spinnerEditor);
    percentSpinner.putClientProperty(FlatClientProperties.STYLE, "arc: 6;");
    var percentField = spinnerEditor.getTextField();
    percentField.setColumns(4);
    percentField.setHorizontalAlignment(SwingConstants.RIGHT);

    JLabel percentSuffix = new JLabel("%");
    percentSuffix.putClientProperty(
        FlatClientProperties.STYLE, "foreground: $Label.disabledForeground;");

    topRow.add(zoomLabel, BorderLayout.WEST);
    topRow.add(percentSpinner, BorderLayout.CENTER);
    topRow.add(percentSuffix, BorderLayout.EAST);
    panel.add(topRow);
    panel.add(Box.createVerticalStrut(6));

    // Zoom slider: 5% to 1000%
    JSlider slider = new JSlider(5, 1000, curPercent);
    slider.putClientProperty(FlatClientProperties.STYLE, "thumbSize: 14,14;");
    panel.add(slider);
    panel.add(Box.createVerticalStrut(8));

    // Connect slider & percentSpinner
    java.util.function.IntConsumer syncZoom =
        val -> {
          if (slider.getValue() != val) {
            slider.setValue(val);
          }
          if (((Number) percentSpinner.getValue()).intValue() != val) {
            percentSpinner.setValue(val);
          }
          final var model = frame.getActiveZoomModel();
          if (model != null) {
            model.setZoomFactor(val / 100.0);
            setZoomText(val + "%");
          }
        };

    percentSpinner.addChangeListener(
        e -> syncZoom.accept(((Number) percentSpinner.getValue()).intValue()));
    slider.addChangeListener(e -> syncZoom.accept(slider.getValue()));
    percentField.addActionListener(
        e -> {
          try {
            percentSpinner.commitEdit();
          } catch (java.text.ParseException ignored) {
            // Keep last valid value
          }
          popover.setVisible(false);
        });

    java.awt.event.MouseWheelListener wheelZoom =
        e -> {
          int cur = ((Number) percentSpinner.getValue()).intValue();
          percentSpinner.setValue(Math.min(1000, Math.max(5, cur - e.getWheelRotation() * 5)));
          e.consume();
        };
    percentSpinner.addMouseWheelListener(wheelZoom);
    slider.addMouseWheelListener(wheelZoom);

    popover.add(panel);
    popover.add(new JSeparator());

    // Presets
    addZoomPresetItem(popover, S.get("headerZoomFit"), () -> {
      if (frame.getZoomControl() != null) {
        frame.getZoomControl().zoomButton.doClick();
      }
    });
    addZoomPresetItem(popover, "50%", () -> {
      if (frame.getActiveZoomModel() != null) {
        frame.getActiveZoomModel().setZoomFactor(0.5);
        setZoomText("50%");
      }
    });
    addZoomPresetItem(popover, S.get("headerZoomReset"), () -> {
      if (frame.getActiveZoomModel() != null) {
        frame.getActiveZoomModel().setZoomFactor(1.0);
        setZoomText("100%");
      }
    });
    addZoomPresetItem(popover, "200%", () -> {
      if (frame.getActiveZoomModel() != null) {
        frame.getActiveZoomModel().setZoomFactor(2.0);
        setZoomText("200%");
      }
    });

    popover.show(parent, parent.getWidth() - popover.getPreferredSize().width, parent.getHeight() + 2);
    percentField.requestFocusInWindow();
    percentField.selectAll();
  }

  private void addZoomPresetItem(JPopupMenu menu, String label, Runnable action) {
    JMenuItem item = new JMenuItem(label);
    item.addActionListener(e -> action.run());
    menu.add(item);
  }

  @Override
  public void updateUI() {
    super.updateUI();
    if (circuitPickerButton != null) {
      initStyle();
      updateState();
    }
  }

  private void attachFileListener(LogisimFile nextFile) {
    if (listenedFile != nextFile) {
      if (listenedFile != null) {
        listenedFile.removeLibraryListener(this);
      }
      listenedFile = nextFile;
      if (listenedFile != null) {
        listenedFile.addLibraryListener(this);
      }
    }
  }

  @Override
  public void libraryChanged(LibraryEvent event) {
    if (event.getAction() == LibraryEvent.DIRTY_STATE) {
      final Runnable syncDirty = () -> {
        updateUndoRedo();
        if (circuitPickerButton != null) {
          circuitPickerButton.repaint();
        }
      };
      if (SwingUtilities.isEventDispatchThread()) {
        syncDirty.run();
      } else {
        SwingUtilities.invokeLater(syncDirty);
      }
    }
  }

  @Override
  public void projectChanged(ProjectEvent event) {
    int act = event.getAction();
    if (act == ProjectEvent.ACTION_SET_FILE) {
      attachFileListener(project != null ? project.getLogisimFile() : null);
    }
    if (act == ProjectEvent.ACTION_SET_CURRENT
        || act == ProjectEvent.ACTION_SET_FILE
        || act == ProjectEvent.ACTION_SET_STATE) {
      if (SwingUtilities.isEventDispatchThread()) {
        updateState();
      } else {
        SwingUtilities.invokeLater(this::updateState);
      }
    } else if (act == ProjectEvent.ACTION_COMPLETE
        || act == ProjectEvent.ACTION_MERGE
        || act == ProjectEvent.UNDO_COMPLETE
        || act == ProjectEvent.REDO_COMPLETE) {
      if (SwingUtilities.isEventDispatchThread()) {
        updateUndoRedo();
        updateTitle();
      } else {
        SwingUtilities.invokeLater(this::updateUndoRedo);
        SwingUtilities.invokeLater(this::updateTitle);
      }
    }
  }

  public void setToolbar(com.cburch.draw.toolbar.Toolbar toolbar) {
    if (centerPanel != null && toolbar != null) {
      centerPanel.removeAll();
      if (circuitPickerButton != null && circuitPickerButton.getParent() != leftPanel) {
        leftPanel.add(circuitPickerButton, leftPanel.getComponentCount() - 2);
      }
      if (pickerSeparator != null) {
        pickerSeparator.setVisible(true);
      }
      if (toolbarSeparator != null) {
        toolbarSeparator.setVisible(true);
      }
      toolbar.setOrientation(com.cburch.draw.toolbar.Toolbar.HORIZONTAL);
      toolbar.setOpaque(false);
      centerPanel.add(toolbar);
      revalidate();
      repaint();
    }
  }

  public void removeToolbar(com.cburch.draw.toolbar.Toolbar toolbar) {
    if (centerPanel != null && toolbar != null && toolbar.getParent() == centerPanel) {
      centerPanel.remove(toolbar);
      toolbar.setOpaque(true);
      if (pickerSeparator != null) {
        pickerSeparator.setVisible(false);
      }
      if (toolbarSeparator != null) {
        toolbarSeparator.setVisible(false);
      }
      if (circuitPickerButton != null && circuitPickerButton.getParent() != centerPanel) {
        centerPanel.add(circuitPickerButton);
      }
      revalidate();
      repaint();
    }
  }

  public JButton getUndoButton() {
    return undoButton;
  }

  public JButton getRedoButton() {
    return redoButton;
  }

  @Override
  public void localeChanged() {
    updateTooltips();
    updateState();
  }

  private void updateTooltips() {
    if (sidebarButton != null) {
      sidebarButton.setToolTipText(S.get("headerToggleSidebar"));
    }
    if (newButton != null) {
      newButton.setToolTipText(S.get("fileNewItem"));
    }
    if (openButton != null) {
      openButton.setToolTipText(S.get("fileOpenItem"));
    }
    if (saveButton != null) {
      saveButton.setToolTipText(S.get("fileSaveItem"));
    }
    if (stepButton != null) {
      stepButton.setToolTipText(S.get("simulateStepTip") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_STEP).getDisplayString() + ")");
    }
    if (tickHalfButton != null) {
      tickHalfButton.setToolTipText(S.get("simulateTickHalfTip") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_TICK_HALF).getDisplayString() + ")");
    }
    if (tickFullButton != null) {
      tickFullButton.setToolTipText(S.get("simulateTickFullTip") + " (" + ((PrefMonitorKeyStroke) AppPreferences.HOTKEY_SIM_TICK_FULL).getDisplayString() + ")");
    }
    if (freqButton != null) {
      freqButton.setToolTipText(S.get("simulateTickFreqMenu"));
    }
    if (zoomOutButton != null) {
      zoomOutButton.setToolTipText(S.get("headerZoomOut"));
    }
    if (zoomButton != null) {
      zoomButton.setToolTipText(S.get("windowToolbarZoomfactor"));
    }
    if (zoomInButton != null) {
      zoomInButton.setToolTipText(S.get("headerZoomIn"));
    }
  }

  // ---------------------------------------------------------------------------
  // Custom Header Bar Layout Manager
  // ---------------------------------------------------------------------------
  private class HeaderBarLayout implements java.awt.LayoutManager {
    @Override
    public void addLayoutComponent(String name, Component comp) {}

    @Override
    public void removeLayoutComponent(Component comp) {}

    @Override
    public Dimension preferredLayoutSize(java.awt.Container parent) {
      Insets insets = parent.getInsets();
      int leftW = leftPanel != null ? leftPanel.getPreferredSize().width : 0;
      int centerW = centerPanel != null ? centerPanel.getPreferredSize().width : 0;
      int rightW = rightPanel != null ? rightPanel.getPreferredSize().width : 0;
      int h = Math.max(leftPanel != null ? leftPanel.getPreferredSize().height : 0,
              Math.max(centerPanel != null ? centerPanel.getPreferredSize().height : 0,
                       rightPanel != null ? rightPanel.getPreferredSize().height : 0));
      return new Dimension(leftW + centerW + rightW + insets.left + insets.right + 40, h + insets.top + insets.bottom);
    }

    @Override
    public Dimension minimumLayoutSize(java.awt.Container parent) {
      return preferredLayoutSize(parent);
    }

    @Override
    public void layoutContainer(java.awt.Container parent) {
      Insets insets = parent.getInsets();
      int totalW = parent.getWidth();
      int totalH = parent.getHeight();
      int availH = totalH - insets.top - insets.bottom;

      // 1. Layout Left Panel
      int leftW = 0;
      if (leftPanel != null) {
        Dimension ld = leftPanel.getPreferredSize();
        leftW = ld.width;
        int ly = insets.top + (availH - ld.height) / 2;
        leftPanel.setBounds(insets.left, ly, leftW, ld.height);
      }

      // 2. Layout Right Panel
      int rightW = 0;
      if (rightPanel != null) {
        Dimension rd = rightPanel.getPreferredSize();
        rightW = rd.width;
        int rx = totalW - insets.right - rightW;
        int ry = insets.top + (availH - rd.height) / 2;
        rightPanel.setBounds(rx, ry, rightW, rd.height);
      }

      // 3. Center circuit switcher when toolbar is not at North; otherwise left-align toolbar
      if (centerPanel != null) {
        Dimension cd = centerPanel.getPreferredSize();
        int minLeft = insets.left + leftW + AppPreferences.getScaled(6);
        int maxRight = totalW - insets.right - rightW - 8;
        int availW = Math.max(0, maxRight - minLeft);
        int cw = Math.min(cd.width, availW);
        int cy = insets.top + (availH - cd.height) / 2;
        int cx = minLeft;
        if (circuitPickerButton != null && circuitPickerButton.getParent() == centerPanel) {
          cx = Math.max(minLeft, Math.min((totalW - cw) / 2, maxRight - cw));
        }
        centerPanel.setBounds(cx, cy, cw, cd.height);
      }
    }
  }
}
