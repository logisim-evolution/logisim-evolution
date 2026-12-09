/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.comp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cburch.logisim.tools.TextEditActions;
import java.awt.Canvas;
import java.awt.Component;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class TextFieldCaretTest {
  private static final Component EVENT_SOURCE = new Canvas();

  @Test
  void metaMenuShortcutSelectsAllText() {
    final var caret = caret("abc", 0, true);

    caret.keyPressed(keyPressed(KeyEvent.VK_A, InputEvent.META_DOWN_MASK));
    caret.keyTyped(keyTyped('x'));

    assertEquals("x", caret.getText());
  }

  @Test
  void metaMenuShortcutIsIgnoredWhenDisabled() {
    final var caret = caret("abc", 0, false);

    caret.keyPressed(keyPressed(KeyEvent.VK_A, InputEvent.META_DOWN_MASK));
    caret.keyTyped(keyTyped('x'));

    assertEquals("xabc", caret.getText());
  }

  @Test
  void menuShortcutZUndoesInProgressTextEdit() {
    final var caret = caret("abc", 3);

    caret.keyTyped(keyTyped('d'));
    caret.keyPressed(keyPressed(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK));

    assertEquals("abc", caret.getText());
  }

  @Test
  void menuShortcutYRedoesInProgressTextEdit() {
    final var caret = caret("abc", 3);

    caret.keyTyped(keyTyped('d'));
    caret.keyPressed(keyPressed(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK));
    assertEquals("abc", caret.getText());
    caret.keyPressed(keyPressed(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK));

    assertEquals("abcd", caret.getText());
  }

  @Test
  void menuShortcutShiftZRedoesInProgressTextEdit() {
    final var caret = caret("abc", 3);

    caret.keyTyped(keyTyped('d'));
    caret.keyPressed(keyPressed(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK));
    assertEquals("abc", caret.getText());
    caret.keyPressed(
        keyPressed(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));

    assertEquals("abcd", caret.getText());
  }

  @Test
  void textEditActionsSelectAllText() {
    final TextEditActions actions = caret("abc", 0);
    final var caret = (TextFieldCaret) actions;

    actions.selectAll();
    caret.keyTyped(keyTyped('x'));

    assertEquals("x", caret.getText());
  }

  @Test
  void textEditActionsUndoAndRedoInProgressTextEdit() {
    final TextEditActions actions = caret("abc", 3);
    final var caret = (TextFieldCaret) actions;

    caret.keyTyped(keyTyped('d'));
    actions.undoTextEdit();
    assertEquals("abc", caret.getText());

    actions.redoTextEdit();
    assertEquals("abcd", caret.getText());
  }

  @Test
  void stopEditingNotifiesCaretListenersBeforeUpdatingTextField() {
    final var field = new TextField(0, 0, TextField.H_LEFT, TextField.V_BASELINE);
    field.setText("abc");
    final var mirroredText = new AtomicReference<>(field.getText());
    field.addTextFieldListener(e -> mirroredText.set(e.getText()));
    final var caret = new TextFieldCaret(field, null, 3, false);
    final var mirroredTextWhenCommitted = new AtomicReference<String>();

    caret.addCaretListener(
        new com.cburch.logisim.tools.CaretListener() {
          @Override
          public void editingCanceled(com.cburch.logisim.tools.CaretEvent e) {}

          @Override
          public void editingStopped(com.cburch.logisim.tools.CaretEvent e) {
            mirroredTextWhenCommitted.set(mirroredText.get());
          }
        });

    caret.keyTyped(keyTyped('d'));
    caret.stopEditing();

    assertEquals("abc", mirroredTextWhenCommitted.get());
  }

  @Test
  void shiftEnterAddsNewlineOnlyToMultilineField() {
    final var caret = multilineCaret("ab", 1);

    caret.keyPressed(keyPressed(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK));
    caret.keyTyped(keyTyped('\n', InputEvent.SHIFT_DOWN_MASK));

    assertEquals("a\nb", caret.getText());
  }

  @Test
  void shiftEnterDoesNotAddNewlineToSingleLineField() {
    final var caret = caret("ab", 1);

    caret.keyPressed(keyPressed(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK));

    assertEquals("ab", caret.getText());
  }

  @Test
  void insertPositionTracksCaretAfterMoving() {
    final var caret = caret("abc", 1);

    caret.keyPressed(keyPressed(KeyEvent.VK_RIGHT, 0));

    assertEquals(2, caret.getInsertPositionOffset());
  }

  @Test
  void caretBoundsExposeTheInsertionPoint() {
    final var caret = caret("abc", 1);
    final var graphics = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB).createGraphics();
    try {
      final var bounds = caret.getCaretBounds(graphics);

      assertEquals(1, bounds.width);
      org.junit.jupiter.api.Assertions.assertTrue(bounds.height > 0);
    } finally {
      graphics.dispose();
    }
  }

  @Test
  void verticalArrowsKeepColumnWithinMultilineText() {
    final var caret = multilineCaret("ab\ncde", 1);

    caret.keyPressed(keyPressed(KeyEvent.VK_DOWN, 0));
    caret.keyTyped(keyTyped('X'));

    assertEquals("ab\ncXde", caret.getText());
  }

  @Test
  void homeMovesToStartOfCurrentLine() {
    final var caret = multilineCaret("ab\ncde", 5);

    caret.keyPressed(keyPressed(KeyEvent.VK_HOME, 0));
    caret.keyTyped(keyTyped('X'));

    assertEquals("ab\nXcde", caret.getText());
  }

  @Test
  void multilinePastePreservesLineBreaksAndNormalizesWindowsEndings() {
    final var caret = multilineCaret("", 0);

    assertEquals("a\nb\nc d", caret.normalizePastedText("a\r\nb\rc\td"));
  }

  private static TextFieldCaret caret(String text, int pos) {
    return caret(text, pos, false);
  }

  private static TextFieldCaret caret(String text, int pos, boolean metaMenuShortcutEnabled) {
    final var field = new TextField(0, 0, TextField.H_LEFT, TextField.V_BASELINE);
    field.setText(text);
    return new TextFieldCaret(field, null, pos, metaMenuShortcutEnabled);
  }

  private static TextFieldCaret multilineCaret(String text, int pos) {
    final var field =
        new TextField(0, 0, TextField.H_LEFT, TextField.V_BASELINE, null, true);
    field.setText(text);
    return new TextFieldCaret(field, null, pos, false);
  }

  private static KeyEvent keyPressed(int keyCode, int modifiers) {
    return new KeyEvent(
        EVENT_SOURCE, KeyEvent.KEY_PRESSED, 0, modifiers, keyCode, KeyEvent.CHAR_UNDEFINED);
  }

  private static KeyEvent keyTyped(char keyChar) {
    return keyTyped(keyChar, 0);
  }

  private static KeyEvent keyTyped(char keyChar, int modifiers) {
    return new KeyEvent(
        EVENT_SOURCE, KeyEvent.KEY_TYPED, 0, modifiers, KeyEvent.VK_UNDEFINED, keyChar);
  }
}
