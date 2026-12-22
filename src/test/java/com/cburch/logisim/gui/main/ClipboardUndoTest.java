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

import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.file.Loader;
import com.cburch.logisim.file.LogisimFile;
import com.cburch.logisim.instance.StdAttr;
import com.cburch.logisim.proj.Action;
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
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Undoing and redoing a copy must not touch what the user has copied elsewhere since. */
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
    project = mock(Project.class);
    when(project.getLogisimFile()).thenReturn(file);

    final var toolkit = mock(Toolkit.class);
    when(toolkit.getSystemClipboard()).thenReturn(systemClipboard);
    toolkits = mockStatic(Toolkit.class);
    toolkits.when(Toolkit::getDefaultToolkit).thenReturn(toolkit);
  }

  @AfterEach
  void restoreToolkit() {
    Clipboard.set(null);
    toolkits.close();
  }

  private Action copy(String label) {
    final var attrs = Pin.FACTORY.createAttributeSet();
    attrs.setValue(StdAttr.LABEL, label);
    final var pin = Pin.FACTORY.createComponent(Location.create(100, 100, false), attrs);
    final var selection = mock(Selection.class);
    when(selection.getComponents()).thenReturn(Set.<Component>of(pin));
    final var action = SelectionActions.copy(selection);
    action.doIt(project);
    return action;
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
  void undoAndRedoSwitchBetweenCopies() {
    final var first = copy("a");
    final var second = copy("b");
    assertEquals("b", pastedLabel());

    second.undo(project);
    assertEquals("a", pastedLabel());
    first.undo(project);
    assertNull(pastedLabel());

    first.doIt(project);
    assertEquals("a", pastedLabel());
    second.doIt(project);
    assertEquals("b", pastedLabel());
  }

  @Test
  void undoAndRedoKeepTextCopiedElsewhere() throws Exception {
    copy("a");
    final var second = copy("b");
    copyTextElsewhere("important");

    second.undo(project);
    assertEquals("important", copiedText());
    second.doIt(project);
    assertEquals("important", copiedText());
    assertNull(pastedLabel());
  }

  @Test
  void redoKeepsTextCopiedAfterUndo() throws Exception {
    copy("a");
    final var second = copy("b");
    second.undo(project);
    copyTextElsewhere("important");

    second.doIt(project);
    assertEquals("important", copiedText());
  }

  @Test
  void redoAfterSkippedUndoStillRestoresLaterCopy() {
    final var first = copy("a");
    copyTextElsewhere("text");
    final var second = copy("b");

    second.undo(project);
    first.undo(project);
    first.doIt(project);
    second.doIt(project);
    assertEquals("b", pastedLabel());
  }

  @Test
  void undoKeepsCopyFromAnotherProject() {
    final var first = copy("a");
    copy("from another project");
    first.undo(project);
    assertEquals("from another project", pastedLabel());
  }

  @Test
  void undoneFirstCopyLeavesClipboardEmpty() {
    copy("a").undo(project);
    final var contents = systemClipboard.getContents(null);
    assertEquals(0, contents.getTransferDataFlavors().length);
    assertFalse(contents.isDataFlavorSupported(Clipboard.COMPONENTS_FLAVOR));
    assertTrue(Clipboard.get(project) == null);
  }
}
