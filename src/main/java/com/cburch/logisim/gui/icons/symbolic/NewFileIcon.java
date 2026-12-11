/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.icons.symbolic;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import javax.swing.UIManager;

/** Scalable vector icon for New File (yellow folded page with accent '+' badge). */
public class NewFileIcon extends VectorBaseIcon {

  private static final Color PAGE_FILL = new Color(0xF2, 0xB7, 0x29);
  private static final Color FOLD_FILL = new Color(0xC9, 0x74, 0x22);
  private static final Color PLUS_FILL = new Color(0x1E, 0x95, 0xE5);

  public NewFileIcon() {
    super(16);
  }

  public NewFileIcon(int baseSize) {
    super(baseSize);
  }

  @Override
  protected void paintSymbolic(Graphics2D g2, int size, Color color) {
    final float u = size / 16.0f;

    // Page body
    final var page = new GeneralPath();
    page.moveTo(3.4f * u, 1.4f * u);
    page.lineTo(10.4f * u, 1.4f * u);
    page.lineTo(14.2f * u, 5.2f * u);
    page.lineTo(14.2f * u, 14.2f * u);
    page.lineTo(3.4f * u, 14.2f * u);
    page.closePath();

    g2.setColor(PAGE_FILL);
    g2.fill(page);

    // Dog-ear fold
    final var fold = new GeneralPath();
    fold.moveTo(10.4f * u, 1.4f * u);
    fold.lineTo(10.4f * u, 5.2f * u);
    fold.lineTo(14.2f * u, 5.2f * u);
    fold.closePath();

    g2.setColor(FOLD_FILL);
    g2.fill(fold);

    // Centered '+' inside page
    final float cx = 8.8f * u;
    final float cy = 8.6f * u;
    final float arm = 3.0f * u;
    final float thick = 2.2f * u;
    final var plus = new Area(new Rectangle2D.Float(cx - arm, cy - thick / 2f, 2f * arm, thick));
    plus.add(new Area(new Rectangle2D.Float(cx - thick / 2f, cy - arm, thick, 2f * arm)));

    final Color accent = UIManager.getColor("Component.accentColor");
    g2.setColor(accent != null ? accent : PLUS_FILL);
    g2.fill(plus);
  }
}
