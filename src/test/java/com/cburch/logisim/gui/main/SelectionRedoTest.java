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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cburch.logisim.circuit.CircuitMutation;
import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.file.Loader;
import com.cburch.logisim.file.LogisimFile;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.std.wiring.Pin;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Redo must bring back the selection the action left, as undo brings back the one before it. */
class SelectionRedoTest {

  private Project project;
  private Selection selection;

  @BeforeEach
  void setUp() throws IOException {
    final var xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <project source="4.0.0" version="1.0">
          <lib desc="#Wiring" name="0"/>
          <main name="main"/>
          <circuit name="main"/>
        </project>
        """;
    final var file =
        LogisimFile.load(
            new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), new Loader(null));
    project = new Project(file);
    project.getCurrentCircuit().setProject(project);
    final var canvas = mock(Canvas.class);
    when(canvas.getCircuit()).thenReturn(project.getCurrentCircuit());
    selection = new Selection(project, canvas);
    when(canvas.getSelection()).thenReturn(selection);
    final var frame = mock(Frame.class);
    when(frame.getCanvas()).thenReturn(canvas);
    project.setFrame(frame, 0);
  }

  private Component selectNewPin() {
    final var pin =
        Pin.FACTORY.createComponent(
            Location.create(100, 100, false), Pin.FACTORY.createAttributeSet());
    final var mutation = new CircuitMutation(project.getCurrentCircuit());
    mutation.add(pin);
    mutation.execute();
    selection.add(pin);
    return pin;
  }

  @Test
  void redoOfPasteBringsBackThePastedComponents() {
    selectNewPin();
    project.doAction(SelectionActions.copy(selection));
    project.doAction(SelectionActions.pasteMaybe(project, selection));
    final var pasted = List.copyOf(selection.getFloatingComponents());
    assertEquals(1, pasted.size());

    project.undoAction();
    assertTrue(selection.getFloatingComponents().isEmpty());

    project.redoAction();
    assertEquals(pasted, List.copyOf(selection.getFloatingComponents()));
  }

  @Test
  void redoOfAnchoredPasteKeepsThePastedComponentsInTheCircuit() {
    selectNewPin();
    project.doAction(SelectionActions.copy(selection));
    project.doAction(SelectionActions.pasteMaybe(project, selection));
    final var pasted = selection.getFloatingComponents().iterator().next();
    project.doAction(SelectionActions.anchorAll(selection));
    assertTrue(project.getCurrentCircuit().contains(pasted));

    project.undoAction();
    assertFalse(project.getCurrentCircuit().contains(pasted));

    project.redoAction();
    assertTrue(project.getCurrentCircuit().contains(pasted));
    assertTrue(selection.getAnchoredComponents().contains(pasted));
    assertTrue(selection.getFloatingComponents().isEmpty());
  }

  @Test
  void redoOfDeleteLeavesNothingSelected() {
    final var pin = selectNewPin();
    project.doAction(SelectionActions.clear(selection));
    project.undoAction();
    assertNotNull(selection.getAnchoredComponents());
    assertTrue(selection.getAnchoredComponents().contains(pin));

    project.redoAction();
    assertFalse(project.getCurrentCircuit().contains(pin));
    assertTrue(selection.isEmpty());
  }
}
