/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.test;

import static com.cburch.logisim.gui.Strings.S;

import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.CircuitState;
import com.cburch.logisim.circuit.TestVectorEvaluator;
import com.cburch.logisim.data.TestException;
import com.cburch.logisim.data.TestVector;
import com.cburch.logisim.gui.generic.OptionPane;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.std.wiring.Pin;
import com.cburch.logisim.util.UniquelyNamedThread;
import javax.swing.SwingUtilities;

public class TestThread extends UniquelyNamedThread {

  private final Project project;
  private final Circuit circuit;
  private final CircuitState circuitState;
  private final TestVector vector;
  private final TestVectorEvaluator evaluator;
  private Model model;
  private boolean canceled = false;
  private boolean paused = false;

  public TestThread(Model model) throws TestException {
    super("TestThread-Model");
    this.model = model;

    this.project = model.getProject();
    this.circuit = model.getCircuit();
    this.circuitState = this.project.getCircuitState().cloneAsNewRootState(this);
    this.vector = model.getVector();
    this.evaluator = new TestVectorEvaluator(circuitState, vector);
  }

  // used only for automated testing via command line arguments
  private TestThread(Project proj, Circuit circuit, TestVector vec) throws TestException {
    super("TestThread-Project");
    this.project = proj;
    this.circuit = circuit;
    this.circuitState = CircuitState.createRootState(this.project, this.circuit, Thread.currentThread());
    this.vector = vec;
    evaluator = new TestVectorEvaluator(circuitState, vector);
  }

  // used only for automated testing via command line arguments
  public static int doTestVector(Project proj, Circuit circuit, String vectorname) {
    System.out.println(S.get("testLoadingVector", vectorname));
    TestVector vec;
    try {
      vec = new TestVector(vectorname);
    } catch (Exception e) {
      System.err.println(S.get("testLoadingFailed", e.getMessage()));
      return -1;
    }

    TestThread tester;
    try {
      tester = new TestThread(proj, circuit, vec);
    } catch (TestException e) {
      System.err.println(S.get("testSetupFailed", e.getMessage()));
      return -1;
    }
    return tester.doTestVector();
  }

  private boolean hasOnlyInputs() {
    for (final var pin : evaluator.getPins()) {
      if (!(pin.getFactory() instanceof Pin) || !Pin.FACTORY.isInputPin(pin)) return false;
    }
    return true;
  }

  public int doTestVector() {
    if (hasOnlyInputs()) System.err.println(S.get("testOnlyInputsWarning"));
    System.out.println(S.get("testRunning", Integer.toString(vector.data.size())));
    final var passFail = evaluator.evaluate((row, report) -> {
      System.out.print((row + 1) + " \r");
      if (report != null && !report.isEmpty()) {
        System.out.println();
        final var vectorNumber = Integer.toString(row + 1);
        final var lineNumber = Integer.toString(vector.lineNumbers[row]);
        final var location = vector.setNumbers[row] > 0
            ? S.get("testVectorLocationWithSetSeq", vectorNumber,
                Integer.toString(vector.setNumbers[row]), Integer.toString(vector.seqNumbers[row]),
                lineNumber)
            : S.get("testVectorLocation", vectorNumber, lineNumber);
        System.err.println(S.get("testFailed", location));
        for (final var e1 : report) System.out.println("  " + e1);
      }
    });
    System.out.println();
    System.out.println(S.get("testResults", Integer.toString(passFail[0]), Integer.toString(passFail[1])));
    return passFail[1];
  }

  public void cancel() {
    canceled = true;
  }

  @Override
  public void run() {
    try {
      if (hasOnlyInputs()) {
        SwingUtilities.invokeLater(() -> OptionPane.showMessageDialog(
            project.getTestFrame(),
            S.get("testOnlyInputsWarning"),
            S.get("testOnlyInputsTitle"),
            OptionPane.WARNING_MESSAGE));
      }
      executeSequentialTests();
    } finally {
      model.stop();
    }
  }

  private void executeSequentialTests() {
    evaluator.evaluate((row, report) -> {
      canceled = canceled || !model.setResult(vector, row, report);
      if (canceled) evaluator.setCanceled(canceled);
    });
  }

  public void setPaused(boolean paused) {
    this.paused = paused;
  }
}
