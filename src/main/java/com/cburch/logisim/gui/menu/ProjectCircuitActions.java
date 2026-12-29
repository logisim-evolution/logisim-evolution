/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.menu;

import static com.cburch.logisim.gui.Strings.S;

import com.cburch.contracts.BaseWindowFocusListenerContract;
import com.cburch.logisim.analyze.gui.Analyzer;
import com.cburch.logisim.analyze.gui.AnalyzerManager;
import com.cburch.logisim.analyze.model.AnalyzerModel;
import com.cburch.logisim.analyze.model.Var;
import com.cburch.logisim.circuit.Analyze;
import com.cburch.logisim.circuit.AnalyzeException;
import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.CircuitAttributes;
import com.cburch.logisim.circuit.CircuitException;
import com.cburch.logisim.circuit.CircuitMutation;
import com.cburch.logisim.circuit.SubcircuitFactory;
import com.cburch.logisim.file.Loader;
import com.cburch.logisim.file.LogisimFile;
import com.cburch.logisim.file.LogisimFileActions;
import com.cburch.logisim.fpga.designrulecheck.CorrectLabel;
import com.cburch.logisim.gui.generic.OptionPane;
import com.cburch.logisim.gui.main.ToolAttributeAction;
import com.cburch.logisim.instance.Instance;
import com.cburch.logisim.instance.StdAttr;
import com.cburch.logisim.prefs.AppPreferences;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.std.wiring.Pin;
import com.cburch.logisim.tools.AddTool;
import com.cburch.logisim.tools.Library;
import com.cburch.logisim.util.JFileChoosers;
import com.cburch.logisim.util.SyntaxChecker;
import com.cburch.logisim.vhdl.base.VhdlContent;
import com.cburch.logisim.vhdl.base.VhdlEntity;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

public class ProjectCircuitActions {
  private ProjectCircuitActions() {
    // dummy, private
  }

  private static void analyzeError(Project proj, String message) {
    OptionPane.showMessageDialog(
        proj.getFrame(), message, S.get("analyzeErrorTitle"), OptionPane.ERROR_MESSAGE);
  }

  private static void configureAnalyzer(
      Project proj,
      Circuit circuit,
      Analyzer analyzer,
      Map<Instance, String> pinNames,
      ArrayList<Var> inputVars,
      ArrayList<Var> outputVars) {
    analyzer.getModel().setVariables(inputVars, outputVars);

    // If there are no inputs or outputs, we stop with that tab selected
    if (inputVars.size() == 0 || outputVars.size() == 0) {
      analyzer.setSelectedTab(Analyzer.IO_TAB);
      return;
    }

    // Attempt to show the corresponding expression
    try {
      Analyze.computeExpression(analyzer.getModel(), circuit, pinNames);
      analyzer.setSelectedTab(Analyzer.EXPRESSION_TAB);
      return;
    } catch (AnalyzeException ex) {
      OptionPane.showMessageDialog(
          proj.getFrame(),
          ex.getMessage(),
          S.get("analyzeNoExpressionTitle"),
          OptionPane.INFORMATION_MESSAGE);
    }

    // As a backup measure, we compute a truth table.
    Analyze.computeTable(analyzer.getModel(), proj, circuit, pinNames);
    analyzer.setSelectedTab(Analyzer.TABLE_TAB);
  }

  public static void doAddCircuit(Project proj) {
    String initialValue = "";
    while (true) {
      final var name = promptForNewName(proj.getFrame(), proj.getLogisimFile(), initialValue, false);
      if (name == null) break;

      if (labelInvalidNotify(name, proj)) {
        initialValue = name;
        continue;
      }

      final var circuit = new Circuit(name, proj.getLogisimFile(), proj);
      proj.doAction(LogisimFileActions.addCircuit(circuit));
      proj.setCurrentCircuit(circuit);
      break;
    }
  }

  private static boolean labelInvalidNotify(String label, Project proj) {
    String err = null;
    /* Checking for valid names */
    if (label.isEmpty()) {
      err = S.get("circuitNameMissingError");
    } else if (CorrectLabel.isKeyword(label, AppPreferences.HdlType.get(), false)) {
      err = "\"" + label + "\": " + S.get("circuitNameKeyword");
    } else if (nameIsInUse(proj, label)) {
      err = "\"" + label + "\": " + S.get("circuitNameExists");
    } else {
      String nameMessage = SyntaxChecker.getErrorMessage(label, AppPreferences.HdlType.get());
      if (nameMessage != null) {
        err = "\"" + label + "\": " + S.get("circuitNameInvalidName") + "\n" + nameMessage;
      }
    }

    if (err != null) {
      OptionPane.showMessageDialog(proj.getFrame(), err, S.get("circuitCreateTitle"), OptionPane.ERROR_MESSAGE);
      return true;
    } else {
      return false;
    }
  }

  private static boolean nameIsInUse(Project proj, String name) {
    for (Library mylib : proj.getLogisimFile().getLibraries()) {
      if (nameIsInLibraries(mylib, name)) return true;
    }
    for (AddTool mytool : proj.getLogisimFile().getTools()) {
      if (SyntaxChecker.namesEqualForCurrentHdl(name, mytool.getName())) return true;
    }
    return false;
  }

  private static boolean nameIsInLibraries(Library lib, String name) {
    for (final var myLib : lib.getLibraries()) {
      if (nameIsInLibraries(myLib, name)) return true;
    }
    for (final var myTool : lib.getTools()) {
      if (SyntaxChecker.namesEqualForCurrentHdl(name, myTool.getName())) return true;
    }
    return false;
  }

  public static void doAddVhdl(Project proj) {
    String initialValue = "";
    while (true) {
      final var name = promptForNewName(proj.getFrame(), proj.getLogisimFile(), initialValue, true);
      if (name == null) break;

      if (VhdlContent.labelVHDLInvalidNotify(name, proj.getLogisimFile())) {
        initialValue = name;
        continue;
      }

      final var content = VhdlContent.create(name, proj.getLogisimFile());
      if (content != null) {
        proj.doAction(LogisimFileActions.addVhdl(content));
        proj.setCurrentHdlModel(content);
        break;
      } else {
        initialValue = name;
      }
    }
  }

  public static void doImportVhdl(Project proj) {
    final var vhdl = proj.getLogisimFile().getLoader().vhdlImportChooser(proj.getFrame());
    if (vhdl == null) return;

    final var content = VhdlContent.parse(null, vhdl, proj.getLogisimFile());
    if (content == null) return;
    if (VhdlContent.labelVHDLInvalidNotify(content.getName(), proj.getLogisimFile())) return;

    proj.doAction(LogisimFileActions.addVhdl(content));
    proj.setCurrentHdlModel(content);
  }

  public static void doAnalyze(Project proj, Circuit circuit) {
    final var pinNames = Analyze.getPinLabels(circuit);
    final var inputVars = new ArrayList<Var>();
    final var outputVars = new ArrayList<Var>();
    var numInputs = 0;
    var numOutputs = 0;
    for (final var entry : pinNames.entrySet()) {
      final var pin = entry.getKey();
      final var isInput = Pin.FACTORY.isInputPin(pin);
      final var width = pin.getAttributeValue(StdAttr.WIDTH).getWidth();
      final var v = new Var(entry.getValue(), width);
      if (isInput) {
        inputVars.add(v);
        numInputs += width;
      } else {
        outputVars.add(v);
        numOutputs += width;
      }
    }
    if (numInputs > AnalyzerModel.MAX_INPUTS) {
      analyzeError(proj, S.get("analyzeTooManyInputsError", "" + AnalyzerModel.MAX_INPUTS));
      return;
    }
    if (numOutputs > AnalyzerModel.MAX_OUTPUTS) {
      analyzeError(proj, S.get("analyzeTooManyOutputsError", "" + AnalyzerModel.MAX_OUTPUTS));
      return;
    }

    final var analyzer = AnalyzerManager.getAnalyzer(proj.getFrame());
    analyzer.getModel().setCurrentCircuit(proj, circuit);
    configureAnalyzer(proj, circuit, analyzer, pinNames, inputVars, outputVars);
    final var frameState = analyzer.getExtendedState();
    if ((frameState & Frame.ICONIFIED) != 0) {
      analyzer.setExtendedState(frameState & ~Frame.ICONIFIED);
    }
    analyzer.toFront();
    analyzer.setVisible(true);
  }

  public static boolean canMoveUp(Project proj, Circuit cur) {
    if (proj == null || cur == null || proj.getLogisimFile() == null) return false;
    final var tools = proj.getLogisimFile().getTools();
    final var tool = proj.getLogisimFile().getAddTool(cur);
    if (tool == null) return false;
    final var idx = tools.indexOf(tool);
    return idx > 0;
  }

  public static boolean canMoveDown(Project proj, Circuit cur) {
    if (proj == null || cur == null || proj.getLogisimFile() == null) return false;
    final var tools = proj.getLogisimFile().getTools();
    final var tool = proj.getLogisimFile().getAddTool(cur);
    if (tool == null) return false;
    final var idx = tools.indexOf(tool);
    return idx >= 0 && idx < tools.size() - 1;
  }
  public static void doMoveCircuit(Project proj, Circuit cur, int delta) {
    final var tool = proj.getLogisimFile().getAddTool(cur);
    if (tool != null) {
      final var oldPos = proj.getLogisimFile().indexOfCircuit(cur);
      final var newPos = oldPos + delta;
      final var toolsCount = proj.getLogisimFile().getTools().size();
      if (newPos >= 0 && newPos < toolsCount) {
        proj.doAction(LogisimFileActions.moveCircuit(tool, newPos));
      }
    }
  }

  public static void doMoveVhdl(Project proj, VhdlContent vhdl, int delta) {
    final var tool = proj.getLogisimFile().getAddTool(vhdl);
    if (tool != null) {
      final var oldPos = proj.getLogisimFile().indexOfVhdl(vhdl);
      final var newPos = oldPos + delta;
      final var toolsCount = proj.getLogisimFile().getTools().size();
      if (newPos >= 0 && newPos < toolsCount) {
        proj.doAction(LogisimFileActions.moveCircuit(tool, newPos));
      }
    }
  }

  public static void doRenameCircuit(Project proj, Circuit cur) {
    final var tool = proj.getLogisimFile().getAddTool(cur);
    if (tool != null) {
      final var name = cur.getName();
      String initialValue = name;
      while (true) {
        final var newName = promptForNewName(proj.getFrame(), proj.getLogisimFile(), initialValue, false);
        if (newName == null || newName.equals(name)) break;

        if (!name.equalsIgnoreCase(newName) && labelInvalidNotify(newName, proj)) {
          initialValue = newName;
          continue;
        }

        try {
          final var mutation = new CircuitMutation(cur);
          mutation.setForCircuit(CircuitAttributes.NAME_ATTR, newName);
          final var action = mutation.toAction(null);
          proj.doAction(action);
        } catch (CircuitException ex) {
          OptionPane.showMessageDialog(proj.getFrame(), ex.getMessage());
        }

        break;
      }
    }
  }

  public static void doRenameVhdl(Project proj, VhdlContent vhdl) {
    final var tool = proj.getLogisimFile().getAddTool(vhdl);
    if (tool != null) {
      final var name = vhdl.getName();
      String initialValue = name;
      while (true) {
        final var newName = promptForNewName(proj.getFrame(), proj.getLogisimFile(), initialValue, true);
        if (newName == null || newName.equals(name)) break;

        if (!name.equalsIgnoreCase(newName) && VhdlContent.labelVHDLInvalidNotify(newName, proj.getLogisimFile())) {
          initialValue = newName;
          continue;
        }

        proj.doAction(ToolAttributeAction.create(tool, VhdlEntity.NAME_ATTR, newName));
        break;
      }
    }
  }

  public static void doRemoveCircuit(Project proj, Circuit circuit) {
    if (proj.getLogisimFile().getCircuits().size() == 1) {
      OptionPane.showMessageDialog(
          proj.getFrame(),
          S.get("circuitRemoveLastError"),
          S.get("circuitRemoveErrorTitle"),
          OptionPane.ERROR_MESSAGE);
    } else if (!proj.getDependencies().canRemove(circuit)) {
      OptionPane.showMessageDialog(
          proj.getFrame(),
          S.get("circuitRemoveUsedError", circuit.getName()),
          S.get("circuitRemoveErrorTitle"),
          OptionPane.ERROR_MESSAGE);
    } else {
      int result = OptionPane.showConfirmDialog(
          proj.getFrame(),
          S.get("circuitRemoveConfirm", circuit.getName()),
          S.get("circuitRemoveConfirmTitle"),
          OptionPane.YES_NO_OPTION);
      if (result == OptionPane.YES_OPTION) {
        proj.doAction(LogisimFileActions.removeCircuit(circuit));
      }
    }
  }

  public static void doRemoveVhdl(Project proj, VhdlContent vhdl) {
    if (!proj.getDependencies().canRemove(vhdl)) {
      OptionPane.showMessageDialog(
          proj.getFrame(),
          S.get("vhdlRemoveUsedError", vhdl.getName()),
          S.get("vhdlRemoveErrorTitle"),
          OptionPane.ERROR_MESSAGE);
    } else {
      int result = OptionPane.showConfirmDialog(
          proj.getFrame(),
          S.get("vhdlRemoveConfirm", vhdl.getName()),
          S.get("vhdlRemoveConfirmTitle"),
          OptionPane.YES_NO_OPTION);
      if (result == OptionPane.YES_OPTION) {
        proj.doAction(LogisimFileActions.removeVhdl(vhdl));
      }
    }
  }

  public static void doSetAsMainCircuit(Project proj, Circuit circuit) {
    proj.doAction(LogisimFileActions.setMainCircuit(circuit));
  }

  /**
   * Ask the user for the name of the new circuit to create. If the name is valid, then it returns
   * it, otherwise it displays an error message and returns null.
   *
   * @param frame Project's frame
   * @param lib Project's logisim file
   * @param initialValue Default suggested value (can be empty if no initial value)
   * @param vhdl If circuit is VHDL or not
   */
  private static String promptForNewName(
      JFrame frame, Library lib, String initialValue, boolean vhdl) {
    String title;
    String prompt;
    if (vhdl) {
      title = S.get("vhdlNameDialogTitle");
      prompt = S.get("vhdlNamePrompt");
    } else {
      title = S.get("circuitNameDialogTitle");
      prompt = S.get("circuitNamePrompt");
    }
    final var field = new JTextField(15);
    field.setText(initialValue);
    final var gbl = new GridBagLayout();
    final var gbc = new GridBagConstraints();
    final var strut = new JPanel(null);
    strut.setPreferredSize(new Dimension(3 * field.getPreferredSize().width / 2, 0));
    gbc.gridx = 0;
    gbc.gridy = GridBagConstraints.RELATIVE;
    gbc.weightx = 1.0;
    gbc.fill = GridBagConstraints.NONE;
    gbc.anchor = GridBagConstraints.LINE_START;
    final var label = new JLabel(prompt);
    gbl.setConstraints(label, gbc);
    final var panel = new JPanel(gbl);
    panel.add(label);
    gbl.setConstraints(field, gbc);
    panel.add(field);
    final var error = new JLabel(" ");
    gbl.setConstraints(error, gbc);
    panel.add(error);
    gbl.setConstraints(strut, gbc);
    panel.add(strut);
    final var pane =
        new JOptionPane(panel, OptionPane.QUESTION_MESSAGE, OptionPane.OK_CANCEL_OPTION);
    pane.setInitialValue(field);
    final var dlog = pane.createDialog(frame, title);
    dlog.addWindowFocusListener(
        new BaseWindowFocusListenerContract() {
          @Override
          public void windowGainedFocus(WindowEvent arg0) {
            field.requestFocus();
          }
        });

    field.selectAll();
    dlog.pack();
    dlog.setVisible(true);
    field.requestFocusInWindow();

    final var action = pane.getValue();
    if (!(action instanceof Integer) || (Integer) action != OptionPane.OK_OPTION) {
      return null;
    }

    return field.getText().trim();
  }

  public static void collectDependencies(
      LogisimFile file, Circuit circuit, Set<Circuit> visitedCircuits, Set<VhdlContent> visitedVhdl) {
    if (file == null || circuit == null) return;
    for (final var comp : circuit.getNonWires()) {
      final var factory = comp.getFactory();
      if (factory instanceof SubcircuitFactory circFact) {
        final var sub = circFact.getSubcircuit();
        if (sub != null && file.contains(sub) && !visitedCircuits.contains(sub) && sub != circuit) {
          visitedCircuits.add(sub);
          collectDependencies(file, sub, visitedCircuits, visitedVhdl);
        }
      } else if (factory instanceof VhdlEntity vhdlFact) {
        final var vhdl = vhdlFact.getContent();
        if (vhdl != null && file.contains(vhdl) && !visitedVhdl.contains(vhdl)) {
          visitedVhdl.add(vhdl);
        }
      }
    }
  }

  public static void doExportCircuit(Project proj, Circuit targetCircuit) {
    if (proj == null || targetCircuit == null) return;

    final var file = proj.getLogisimFile();
    final var dependentCircuits = new LinkedHashSet<Circuit>();
    final var dependentVhdl = new LinkedHashSet<VhdlContent>();
    collectDependencies(file, targetCircuit, dependentCircuits, dependentVhdl);

    Map<Circuit, String> renamedMap = null;
    if (!dependentCircuits.isEmpty()) {
      final var dialog =
          new ExportSubcircuitDialog(
              proj.getFrame(), targetCircuit, new ArrayList<>(dependentCircuits));
      dialog.setVisible(true);
      if (!dialog.isApproved()) return;
      renamedMap = dialog.getRenamedCircuits();
    }

    final var defaultFile = new File(targetCircuit.getName() + ".circ");
    final var chooser = JFileChoosers.createSelected(defaultFile);
    chooser.setFileFilter(Loader.LOGISIM_FILTER);
    chooser.setDialogTitle(S.get("exportSubcircuitTitle", targetCircuit.getName()));

    final var check = chooser.showSaveDialog(proj.getFrame());
    if (check != JFileChooser.APPROVE_OPTION) return;

    var dest = chooser.getSelectedFile();
    if (dest == null) return;
    if (!dest.getName().toLowerCase(Locale.ROOT).endsWith(".circ")) {
      dest = new File(dest.getParentFile(), dest.getName() + ".circ");
    }

    if (dest.exists()) {
      final var confirm =
          OptionPane.showConfirmDialog(
              proj.getFrame(),
              S.get("confirmOverwriteMessage", dest.getName()),
              S.get("confirmOverwriteTitle"),
              OptionPane.YES_NO_OPTION);
      if (confirm != OptionPane.YES_OPTION) return;
    }

    final var originalNames = new HashMap<Circuit, String>();
    if (renamedMap != null) {
      for (final var entry : renamedMap.entrySet()) {
        final var circ = entry.getKey();
        final var newName = entry.getValue();
        originalNames.put(circ, circ.getName());
        circ.setName(newName);
      }
    }

    try {
      final var loader = proj.getLogisimFile().getLoader();
      final var exportFile = LogisimFile.createEmpty(loader);

      for (final var lib : proj.getLogisimFile().getLibraries()) {
        exportFile.addLibrary(lib);
      }
      exportFile.addCircuit(targetCircuit);
      for (final var circ : dependentCircuits) {
        exportFile.addCircuit(circ);
      }
      for (final var vhdl : dependentVhdl) {
        exportFile.addVhdlContent(vhdl);
      }
      exportFile.setMainCircuit(targetCircuit);
      exportFile.getOptions().copyFrom(proj.getLogisimFile().getOptions(), exportFile);

      try (final var out = new FileOutputStream(dest)) {
        exportFile.write(out, loader, dest);
      }

      OptionPane.showMessageDialog(
          proj.getFrame(),
          String.format(S.get("exportSubcircuitSuccess"), dest.getName()),
          S.get("exportSubcircuitTitle", targetCircuit.getName()),
          OptionPane.INFORMATION_MESSAGE);
    } catch (Exception ex) {
      OptionPane.showMessageDialog(
          proj.getFrame(),
          ex.getMessage(),
          S.get("exportSubcircuitTitle", targetCircuit.getName()),
          OptionPane.ERROR_MESSAGE);
    } finally {
      if (!originalNames.isEmpty()) {
        for (final var entry : originalNames.entrySet()) {
          entry.getKey().setName(entry.getValue());
        }
      }
    }
  }
}
