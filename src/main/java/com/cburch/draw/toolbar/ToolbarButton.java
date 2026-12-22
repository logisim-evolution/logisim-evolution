/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.draw.toolbar;

import com.cburch.contracts.BaseMouseListenerContract;
import com.cburch.logisim.prefs.AppPreferences;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;
import javax.swing.UIManager;

class ToolbarButton extends JComponent implements BaseMouseListenerContract {
  private static final long serialVersionUID = 1L;

  private static final int MIN_SIZE = 28;

  private final Toolbar toolbar;
  private final ToolbarItem item;
  private boolean isHovered = false;

  ToolbarButton(Toolbar toolbar, ToolbarItem item) {
    this.toolbar = toolbar;
    this.item = item;
    addMouseListener(this);
    setFocusable(true);
    setToolTipText("");
  }

  public ToolbarItem getItem() {
    return item;
  }

  @Override
  public Dimension getMinimumSize() {
    return getPreferredSize();
  }

  @Override
  public Dimension getPreferredSize() {
    if (item instanceof ToolbarSeparator) {
      return item.getDimension(toolbar.getOrientation());
    }
    final var dim = item.getDimension(toolbar.getOrientation());
    final int w = Math.max(AppPreferences.getScaled(MIN_SIZE), dim.width + AppPreferences.getScaled(6));
    final int h = Math.max(AppPreferences.getScaled(MIN_SIZE), dim.height + AppPreferences.getScaled(6));
    return new Dimension(w, h);
  }

  @Override
  public String getToolTipText(MouseEvent e) {
    return item.getToolTip();
  }

  @Override
  public void mouseClicked(MouseEvent e) {
    // dummy
  }

  @Override
  public void mouseEntered(MouseEvent e) {
    isHovered = true;
    repaint();
  }

  @Override
  public void mouseExited(MouseEvent e) {
    isHovered = false;
    toolbar.setPressed(null);
    repaint();
  }

  @Override
  public void mousePressed(MouseEvent e) {
    if (item != null && (item.isSelectable() || (item instanceof ToolbarClickableItem))) {
      toolbar.setPressed(this);
      repaint();
    }
  }

  @Override
  public void mouseReleased(MouseEvent e) {
    if (toolbar.getPressed() == this) {
      toolbar.setPressed(null);
      repaint();
      if (item != null && item.isSelectable()) {
        toolbar.getToolbarModel().itemSelected(item);
      } else if (item != null && item instanceof ToolbarClickableItem clickableItem) {
        clickableItem.clicked();
      }
    }
  }

  @Override
  public void paintComponent(Graphics g) {
    if (item instanceof ToolbarSeparator) {
      item.paintIcon(ToolbarButton.this, g);
      return;
    }

    final var g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

    final int w = getWidth();
    final int h = getHeight();
    final int inset = AppPreferences.getScaled(2);
    final int rw = w - 2 * inset;
    final int rh = h - 2 * inset;
    final int arc = AppPreferences.getScaled(6);
    final boolean selected = toolbar.getToolbarModel().isSelected(item);
    final boolean pressed = (toolbar.getPressed() == this);

    if (selected) {
      Color accent = UIManager.getColor("Component.accentColor");
      if (accent == null) accent = new Color(53, 132, 228);
      g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 55));
      g2.fillRoundRect(inset, inset, rw, rh, arc, arc);
      g2.setColor(accent);
      g2.setStroke(new BasicStroke(AppPreferences.getScaled(1.5f)));
      g2.drawRoundRect(inset, inset, rw, rh, arc, arc);
    } else if (pressed) {
      Color pressBg = UIManager.getColor("Button.pressedBackground");
      if (pressBg == null) pressBg = new Color(128, 128, 128, 60);
      g2.setColor(pressBg);
      g2.fillRoundRect(inset, inset, rw, rh, arc, arc);
    } else if (isHovered) {
      Color hoverBg = UIManager.getColor("Button.hoverBackground");
      if (hoverBg == null) hoverBg = new Color(128, 128, 128, 35);
      g2.setColor(hoverBg);
      g2.fillRoundRect(inset, inset, rw, rh, arc, arc);
    }
    g2.dispose();

    final var dim = item.getDimension(toolbar.getOrientation());
    final int iconX = (w - dim.width) / 2;
    final int iconY = (h - dim.height) / 2;
    final var gIcon = g.create();
    if (gIcon instanceof Graphics2D g2d && AppPreferences.UI_ANTIALIASING.getBoolean()) {
      g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }
    gIcon.translate(iconX, iconY);
    if (pressed && item instanceof ToolbarClickableItem clickableItem) {
      clickableItem.paintPressedIcon(ToolbarButton.this, gIcon);
    } else {
      item.paintIcon(ToolbarButton.this, gIcon);
    }
    gIcon.dispose();
  }
}
