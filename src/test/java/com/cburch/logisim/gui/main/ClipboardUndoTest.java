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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.cburch.logisim.circuit.CircuitMutation;
import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.file.Loader;
import com.cburch.logisim.file.LogisimFile;
import com.cburch.logisim.instance.StdAttr;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.std.wiring.Pin;
import java.awt.Toolkit;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Undo and redo must never change the clipboard. */
class ClipboardUndoTest {

  /** In-memory clipboard that reports lost ownership at once instead of on the event thread. */
  private static class FakeClipboard extends java.awt.datatransfer.Clipboard {
    FakeClipboard() {
      super("test");
    }

    @Override
    public synchronized void setContents(Transferable newContents, ClipboardOwner newOwner) {
      final var oldOwner = owner;
      final var oldContents = contents;
      owner = newOwner;
      contents = newContents;
      if (oldOwner != null && oldOwner != newOwner) oldOwner.lostOwnership(this, oldContents);
    }
  }

  private final FakeClipboard systemClipboard = new FakeClipboard();
  private MockedStatic<Toolkit> toolkits;
  private Project project;
  private Selection selection;

  @BeforeEach
  void useFakeClipboard() throws IOException {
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

    final var toolkit = mock(Toolkit.class);
    when(toolkit.getSystemClipboard()).thenReturn(systemClipboard);
    toolkits = mockStatic(Toolkit.class);
    toolkits.when(Toolkit::getDefaultToolkit).thenReturn(toolkit);
  }

  @AfterEach
  void restoreToolkit() {
    toolkits.close();
  }

  /** Adds a pin to the circuit and selects it. */
  private Component selectNewPin(String label) {
    final var attrs = Pin.FACTORY.createAttributeSet();
    attrs.setValue(StdAttr.LABEL, label);
    final var pin = Pin.FACTORY.createComponent(Location.create(100, 100, false), attrs);
    final var mutation = new CircuitMutation(project.getCurrentCircuit());
    mutation.add(pin);
    mutation.execute();
    selection.add(pin);
    return pin;
  }

  private void copyTextElsewhere(String text) {
    systemClipboard.setContents(new StringSelection(text), null);
  }

  private String copiedText() throws Exception {
    return (String) systemClipboard.getContents(null).getTransferData(DataFlavor.stringFlavor);
  }

  /** Label of the pin that would be pasted, or null if there is nothing to paste. */
  private String pastedLabel() {
    final var clip = Clipboard.get(project);
    if (clip == null) return null;
    assertEquals(1, clip.getComponents().size());
    return clip.getComponents().iterator().next().getAttributeSet().getValue(StdAttr.LABEL);
  }

  @Test
  void copyIsNotUndoable() {
    selectNewPin("a");

    SelectionActions.copy(project, selection);

    assertEquals("a", pastedLabel());
    assertNull(project.getLastAction());
  }

  @Test
  void copyKeepsWhatCanBeRedone() {
    final var pin = selectNewPin("a");
    project.doAction(SelectionActions.clear(selection));
    project.undoAction();

    SelectionActions.copy(project, selection);
    project.redoAction();

    assertFalse(project.getCurrentCircuit().contains(pin));
    assertEquals("a", pastedLabel());
  }

  @Test
  void undoAndRedoOfCutKeepTheCutComponentsOnTheClipboard() {
    final var circuit = project.getCurrentCircuit();
    final var pin = selectNewPin("a");

    project.doAction(SelectionActions.cut(selection));
    assertFalse(circuit.contains(pin));
    assertEquals("a", pastedLabel());

    project.undoAction();
    assertTrue(circuit.contains(pin));
    assertEquals("a", pastedLabel());

    project.redoAction();
    assertFalse(circuit.contains(pin));
    assertEquals("a", pastedLabel());
  }

  @Test
  void undoAndRedoOfCutKeepTextCopiedElsewhere() throws Exception {
    final var circuit = project.getCurrentCircuit();
    final var pin = selectNewPin("a");
    project.doAction(SelectionActions.cut(selection));
    copyTextElsewhere("important");

    project.undoAction();
    assertTrue(circuit.contains(pin));
    assertEquals("important", copiedText());

    project.redoAction();
    assertFalse(circuit.contains(pin));
    assertEquals("important", copiedText());
    assertNull(pastedLabel());
  }
}
