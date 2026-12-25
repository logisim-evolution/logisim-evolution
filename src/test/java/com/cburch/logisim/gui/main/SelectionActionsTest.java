/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.CircuitMutation;
import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.file.Loader;
import com.cburch.logisim.file.LogisimFile;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.std.base.Text;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SelectionActionsTest {
  private Project project;
  private Circuit circuit;
  private Selection selection;
  private Component original;

  @BeforeEach
  void setUp() {
    project = spy(new Project(LogisimFile.createNew(new Loader(null), null)));
    circuit = project.getCurrentCircuit();
    circuit.setProject(project);
    final var canvas = mock(Canvas.class);
    final var frame = mock(Frame.class);
    when(canvas.getCircuit()).thenReturn(circuit);
    when(canvas.getProject()).thenReturn(project);
    when(frame.getCanvas()).thenReturn(canvas);
    doReturn(frame).when(project).getFrame();
    selection = new Selection(project, canvas);

    original =
        Text.FACTORY.createComponent(
            Location.create(100, 100, false), Text.FACTORY.createAttributeSet());
    final var mutation = new CircuitMutation(circuit);
    mutation.add(original);
    mutation.execute();
    selection.add(original);
  }

  @AfterEach
  void tearDown() {
    Clipboard.set(null);
  }

  @Test
  void redoRestoresFloatingPaste() {
    project.doAction(SelectionActions.copy(selection));
    project.doAction(SelectionActions.pasteMaybe(project, selection));
    final var pasted = Set.copyOf(selection.getFloatingComponents());
    assertEquals(1, pasted.size());

    project.undoAction();
    assertTrue(selection.getFloatingComponents().isEmpty());

    project.redoAction();
    assertEquals(pasted, Set.copyOf(selection.getFloatingComponents()));
    assertEquals(Set.of(original), circuit.getNonWires());
  }

  @Test
  void redoRestoresFloatingDuplicate() {
    project.doAction(SelectionActions.duplicate(selection));
    final var duplicated = Set.copyOf(selection.getFloatingComponents());
    assertEquals(1, duplicated.size());

    project.undoAction();
    project.redoAction();

    assertEquals(duplicated, Set.copyOf(selection.getFloatingComponents()));
  }

  @Test
  void redoOfAnchoredPasteLeavesNothingFloating() {
    project.doAction(SelectionActions.copy(selection));
    project.doAction(SelectionActions.pasteMaybe(project, selection));
    project.doAction(SelectionActions.anchorAll(selection));
    final var anchored = Set.copyOf(circuit.getNonWires());
    assertEquals(2, anchored.size());

    project.undoAction();
    assertEquals(Set.of(original), circuit.getNonWires());

    project.redoAction();
    assertEquals(anchored, circuit.getNonWires());
    assertTrue(selection.getFloatingComponents().isEmpty());
  }

  @Test
  void redoOfCutLeavesSelectionEmpty() {
    project.doAction(SelectionActions.cut(selection));
    project.undoAction();
    assertEquals(Set.of(original), circuit.getNonWires());

    project.redoAction();
    assertTrue(circuit.getNonWires().isEmpty());
    assertTrue(selection.isEmpty());
  }
}
