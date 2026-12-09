/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.comp;

import com.cburch.logisim.data.Bounds;
import com.cburch.logisim.tools.Caret;
import com.cburch.logisim.tools.CaretEvent;
import com.cburch.logisim.tools.CaretListener;
import com.cburch.logisim.tools.TextEditActions;
import com.cburch.logisim.util.GraphicsUtil;
import com.cburch.logisim.util.MacCompatibility;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedList;

class TextFieldCaret implements Caret, TextFieldListener, TextEditActions {

  public static final Color EDIT_BACKGROUND = new Color(0xff, 0xff, 0x99);
  public static final Color EDIT_BORDER = Color.DARK_GRAY;
  public static final Color SELECTION_BACKGROUND = new Color(0x99, 0xcc, 0xff);

  private final LinkedList<CaretListener> listeners = new LinkedList<>();
  private final Deque<EditState> redoStack = new ArrayDeque<>();
  private final Deque<EditState> undoStack = new ArrayDeque<>();
  private final TextField field;
  private final Graphics g;
  private final boolean metaMenuShortcutEnabled;
  private String oldText;
  private String curText;
  private int pos;
  private int end;

  private record EditState(String text, int pos, int end) {}

  public TextFieldCaret(TextField field, Graphics g, int pos) {
    this(field, g, pos, MacCompatibility.isRunningOnMac());
  }

  TextFieldCaret(TextField field, Graphics g, int pos, boolean metaMenuShortcutEnabled) {
    this.field = field;
    this.g = g;
    this.metaMenuShortcutEnabled = metaMenuShortcutEnabled;
    this.oldText = field.getText();
    this.curText = field.getText();
    this.pos = pos;
    this.end = pos;

    final var font = field.getFont();
    if (font != null) g.setFont(font);

    field.addTextFieldListener(this);
  }

  public TextFieldCaret(TextField field, Graphics g, int x, int y) {
    this(field, g, 0);
    pos = end = findCaret(x, y);
  }

  @Override
  public void addCaretListener(CaretListener l) {
    listeners.add(l);
  }

  @Override
  public void cancelEditing() {
    final var e = new CaretEvent(this, oldText, oldText);
    curText = oldText;
    pos = curText.length();
    end = pos;
    for (final var l : new ArrayList<>(listeners)) {
      l.editingCanceled(e);
    }
    field.removeTextFieldListener(this);
  }

  @Override
  public void commitText(String text) {
    curText = text;
    pos = curText.length();
    end = pos;
    clearEditHistory();
    field.setText(text);
  }

  @Override
  public void draw(Graphics g) {
    final var x = field.getX();
    final var y = field.getY();
    final var halign = field.getHAlign();
    final var valign = field.getVAlign();
    if (field.getFont() != null) g.setFont(field.getFont());

    // draw boundary
    final var box = getBounds(g);
    g.setColor(EDIT_BACKGROUND);
    g.fillRect(box.getX(), box.getY(), box.getWidth(), box.getHeight());
    g.setColor(EDIT_BORDER);
    g.drawRect(box.getX(), box.getY(), box.getWidth(), box.getHeight());

    // draw selection
    if (pos != end) {
      g.setColor(SELECTION_BACKGROUND);
      for (final var selection :
          GraphicsUtil.getTextSelectionBounds(g, curText, x, y, pos, end, halign, valign)) {
        g.fillRect(
            selection.x, selection.y - 1, selection.width + 1, selection.height + 2);
      }
    }

    // draw text
    g.setColor(Color.BLACK);
    GraphicsUtil.drawText(g, curText, x, y, halign, valign);

    // draw cursor
    if (pos == end) {
      final var p = GraphicsUtil.getTextCursor(g, curText, x, y, pos, halign, valign);
      g.drawLine(p.x, p.y, p.x, p.y + p.height);
    }
  }

  @Override
  public String getText() {
    return curText;
  }

  @Override
  public Rectangle getCaretBounds(Graphics graphics) {
    if (graphics == null) return null;
    final var x = field.getX();
    final var y = field.getY();
    if (field.getFont() != null) graphics.setFont(field.getFont());
    return GraphicsUtil.getTextCursor(
        graphics, curText, x, y, pos, field.getHAlign(), field.getVAlign());
  }

  @Override
  public int getInsertPositionOffset() {
    return pos;
  }

  @Override
  public Bounds getBounds(Graphics g) {
    final var x = field.getX();
    final var y = field.getY();
    final var halign = field.getHAlign();
    final var valign = field.getVAlign();
    final var font = field.getFont();
    final var bds = Bounds.create(GraphicsUtil.getTextBounds(g, font, curText, x, y, halign, valign));
    return bds.add(field.getBounds(g)).expand(3);
  }

  @Override
  public void keyPressed(KeyEvent e) {
    if ((e.getModifiersEx() & InputEvent.ALT_DOWN_MASK) != 0) return;
    final var shift = ((e.getModifiersEx() & InputEvent.SHIFT_DOWN_MASK) != 0);
    final var ctrl = ((e.getModifiersEx() & InputEvent.CTRL_DOWN_MASK) != 0);
    final var meta = ((e.getModifiersEx() & InputEvent.META_DOWN_MASK) != 0);
    final var metaMenuShortcut = metaMenuShortcutEnabled && meta;
    if (meta && !metaMenuShortcut) return;
    final var menuShortcut = ctrl || metaMenuShortcut;
    if (!metaMenuShortcut) arrowKeyMaybePressed(e, shift, ctrl);
    if (e.isConsumed()) return;
    if (menuShortcut)
      controlKeyPressed(e, shift);
    else
      normalKeyPressed(e, shift);
  }

  protected boolean wordBoundary(int pos) {
    return (pos == 0
        || pos >= curText.length()
        || (Character.isWhitespace(curText.charAt(pos - 1))
            != Character.isWhitespace(curText.charAt(pos))));
  }

  protected boolean allowedCharacter(char c) {
    return (c != KeyEvent.CHAR_UNDEFINED) && !Character.isISOControl(c);
  }

  protected void moveCaret(int dx, int dy, boolean shift, boolean ctrl) {
    if (!shift) normalizeSelection();

    if (dy < 0) {
      pos = field.isMultiline() ? adjacentLinePosition(pos, -1) : 0;
    } else if (dy > 0) {
      pos = field.isMultiline() ? adjacentLinePosition(pos, 1) : curText.length();
    } else if (pos + dx >= 0 && pos + dx <= curText.length()) {
      if (!shift && pos != end) {
        if (dx < 0) end = pos;
        else pos = end;
      } else {
        pos += dx;
      }
      while (ctrl && !wordBoundary(pos)) pos += dx;
    }

    if (!shift) end = pos;
  }

  @SuppressWarnings("fallthrough")
  protected void controlKeyPressed(KeyEvent e, boolean shift) {
    switch (e.getKeyCode()) {
      case KeyEvent.VK_A:
        selectAll();
        e.consume();
        break;
      case KeyEvent.VK_CUT:
      case KeyEvent.VK_X:
        cut();
        e.consume();
        break;
      case KeyEvent.VK_COPY:
      case KeyEvent.VK_C:
        copy();
        e.consume();
        break;
      case KeyEvent.VK_INSERT:
      case KeyEvent.VK_PASTE:
      case KeyEvent.VK_V:
        paste();
        e.consume();
        break;
      case KeyEvent.VK_Z:
        if (shift) {
          redoTextEdit();
        } else {
          undoTextEdit();
        }
        e.consume();
        break;
      case KeyEvent.VK_Y:
        redoTextEdit();
        e.consume();
        break;
      default:// ignore
    }
  }

  protected void arrowKeyMaybePressed(KeyEvent e, boolean shift, boolean ctrl) {
    switch (e.getKeyCode()) {
      case KeyEvent.VK_LEFT, KeyEvent.VK_KP_LEFT -> {
        moveCaret(-1, 0, shift, ctrl);
        e.consume();
      }
      case KeyEvent.VK_RIGHT, KeyEvent.VK_KP_RIGHT -> {
        moveCaret(1, 0, shift, ctrl);
        e.consume();
      }
      case KeyEvent.VK_UP, KeyEvent.VK_KP_UP -> {
        moveCaret(0, -1, shift, ctrl);
        e.consume();
      }
      case KeyEvent.VK_DOWN, KeyEvent.VK_KP_DOWN -> {
        moveCaret(0, 1, shift, ctrl);
        e.consume();
      }
      case KeyEvent.VK_HOME -> {
        pos = field.isMultiline() && !ctrl ? lineStart(pos) : 0;
        if (!shift) {
          end = pos;
        }
        e.consume();
      }
      case KeyEvent.VK_END -> {
        pos = field.isMultiline() && !ctrl ? lineEnd(pos) : curText.length();
        if (!shift) {
          end = pos;
        }
        e.consume();
      }
    }
  }

  protected void normalKeyPressed(KeyEvent e, boolean shift) {
    switch (e.getKeyCode()) {
      case KeyEvent.VK_ESCAPE, KeyEvent.VK_CANCEL -> cancelEditing();
      case KeyEvent.VK_CLEAR -> {
        if (!curText.isEmpty()) {
          rememberEdit();
          curText = "";
          end = pos = 0;
        }
      }
      case KeyEvent.VK_ENTER -> {
        if (field.isMultiline() && shift) {
          rememberEdit();
          replaceSelection("\n");
        } else {
          stopEditing();
        }
        e.consume();
      }
      case KeyEvent.VK_BACK_SPACE -> {
        if (pos != end) {
          rememberEdit();
          deleteSelection();
        } else if (pos > 0) {
          rememberEdit();
          curText = curText.substring(0, pos - 1) + curText.substring(pos);
          --pos;
          end = pos;
        }
      }
      case KeyEvent.VK_DELETE -> {
        if (pos != end) {
          rememberEdit();
          deleteSelection();
        } else if (pos < curText.length()) {
          rememberEdit();
          curText = curText.substring(0, pos) + curText.substring(pos + 1);
        }
      }
      default -> {
        // ignore
      }
    }
  }

  @Override
  public void keyTyped(KeyEvent e) {
    final var ign = InputEvent.ALT_DOWN_MASK | InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK;
    if ((e.getModifiersEx() & ign) != 0) return;

    final var c = e.getKeyChar();
    if (allowedCharacter(c)) {
      rememberEdit();
      replaceSelection(String.valueOf(c));
    } else if (c == '\n' && !(field.isMultiline() && e.isShiftDown())) {
      stopEditing();
    }
  }

  private void clearEditHistory() {
    redoStack.clear();
    undoStack.clear();
  }

  @Override
  public boolean canCopy() {
    return pos != end;
  }

  @Override
  public boolean canCut() {
    return canCopy();
  }

  @Override
  public boolean canPaste() {
    try {
      return Toolkit.getDefaultToolkit()
          .getSystemClipboard()
          .isDataFlavorAvailable(DataFlavor.stringFlavor);
    } catch (Exception ignored) {
      return false;
    }
  }

  @Override
  public boolean canRedoTextEdit() {
    return !redoStack.isEmpty();
  }

  @Override
  public boolean canSelectAll() {
    return !curText.isEmpty();
  }

  @Override
  public boolean canUndoTextEdit() {
    return !undoStack.isEmpty();
  }

  @Override
  public void copy() {
    if (!canCopy()) return;
    final var selection = getSelectedText();
    Toolkit.getDefaultToolkit()
        .getSystemClipboard()
        .setContents(new StringSelection(selection), null);
  }

  @Override
  public void cut() {
    if (!canCut()) return;
    copy();
    rememberEdit();
    deleteSelection();
  }

  private EditState currentEditState() {
    return new EditState(curText, pos, end);
  }

  private void deleteSelection() {
    normalizeSelection();
    curText = curText.substring(0, pos) + (end < curText.length() ? curText.substring(end) : "");
    end = pos;
  }

  @Override
  public String getSelectedText() {
    if (pos == end) return null;
    final var pp = Math.min(pos, end);
    final var ee = Math.max(pos, end);
    return curText.substring(pp, ee);
  }

  String normalizePastedText(String s) {
    final var result = new StringBuilder();
    var lastWasSpace = false;
    for (var i = 0; i < s.length(); i++) {
      var c = s.charAt(i);
      if (field.isMultiline() && (c == '\r' || c == '\n')) {
        if (c == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') i++;
        result.append('\n');
        lastWasSpace = false;
        continue;
      }
      if (!allowedCharacter(c)) {
        if (lastWasSpace) continue;
        c = ' ';
      }
      lastWasSpace = (c == ' ');
      result.append(c);
    }
    return result.toString();
  }

  private void redoEdit() {
    if (redoStack.isEmpty()) return;
    undoStack.push(currentEditState());
    restoreEditState(redoStack.pop());
  }

  @Override
  public void redoTextEdit() {
    redoEdit();
  }

  private void rememberEdit() {
    undoStack.push(currentEditState());
    redoStack.clear();
  }

  private void replaceSelection(String replacement) {
    normalizeSelection();
    curText =
        (end < curText.length())
            ? curText.substring(0, pos) + replacement + curText.substring(end)
            : curText.substring(0, pos) + replacement;
    pos += replacement.length();
    end = pos;
  }

  private void restoreEditState(EditState state) {
    curText = state.text();
    pos = state.pos();
    end = state.end();
  }

  @Override
  public void paste() {
    try {
      String s =
          (String)
              Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
      final var replacement = normalizePastedText(s);
      if (!replacement.isEmpty()) {
        rememberEdit();
        replaceSelection(replacement);
      }
    } catch (Exception ignored) {
      // no text available from clipboard
    }
  }

  @Override
  public void selectAll() {
    pos = 0;
    end = curText.length();
  }

  private void undoEdit() {
    if (undoStack.isEmpty()) return;
    redoStack.push(currentEditState());
    restoreEditState(undoStack.pop());
  }

  @Override
  public void undoTextEdit() {
    undoEdit();
  }

  protected void normalizeSelection() {
    if (pos > end) {
      int t = end;
      end = pos;
      pos = t;
    }
  }

  private int adjacentLinePosition(int offset, int direction) {
    final var start = lineStart(offset);
    final var column = offset - start;
    if (direction < 0) {
      if (start == 0) return offset;
      final var previousEnd = start - 1;
      final var previousStart = lineStart(previousEnd);
      return previousStart + Math.min(column, previousEnd - previousStart);
    }
    final var endOfLine = lineEnd(offset);
    if (endOfLine == curText.length()) return offset;
    final var nextStart = endOfLine + 1;
    return nextStart + Math.min(column, lineEnd(nextStart) - nextStart);
  }

  private int lineEnd(int offset) {
    final var newline = curText.indexOf('\n', offset);
    return newline < 0 ? curText.length() : newline;
  }

  private int lineStart(int offset) {
    return offset <= 0 ? 0 : curText.lastIndexOf('\n', offset - 1) + 1;
  }

  @Override
  public void mouseDragged(MouseEvent e) {
    end = findCaret(e.getX(), e.getY());
  }

  @Override
  public void mousePressed(MouseEvent e) {
    pos = end = findCaret(e.getX(), e.getY());
  }

  @Override
  public void mouseReleased(MouseEvent e) {
    end = findCaret(e.getX(), e.getY());
  }

  protected int findCaret(int x, int y) {
    x -= field.getX();
    y -= field.getY();
    final var halign = field.getHAlign();
    final var valign = field.getVAlign();
    return GraphicsUtil.getTextPosition(g, curText, x, y, halign, valign);
  }

  @Override
  public void removeCaretListener(CaretListener l) {
    listeners.remove(l);
  }

  @Override
  public void stopEditing() {
    final var e = new CaretEvent(this, oldText, curText);
    for (final var l : new ArrayList<>(listeners)) {
      l.editingStopped(e);
    }
    field.removeTextFieldListener(this);
  }

  @Override
  public void textChanged(TextFieldEvent e) {
    curText = field.getText();
    oldText = curText;
    pos = curText.length();
    end = pos;
    clearEditHistory();
  }
}
