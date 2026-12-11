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
import java.awt.geom.GeneralPath;

/** Scalable vector icon for Open File (yellow/amber open folder). */
public class OpenFileIcon extends VectorBaseIcon {

  private static final Color FRONT_FILL = new Color(0xF2, 0xB7, 0x29);
  private static final Color BACK_FILL = new Color(0xC9, 0x74, 0x22);

  public OpenFileIcon() {
    super(16);
  }

  public OpenFileIcon(int baseSize) {
    super(baseSize);
  }

  @Override
  protected void paintSymbolic(Graphics2D g2, int size, Color color) {
    final float u = size / 16.0f;

    // Back folder tab
    final var back = new GeneralPath();
    back.moveTo(1.2f * u, 13.6f * u);
    back.lineTo(1.2f * u, 2.8f * u);
    back.lineTo(6.4f * u, 2.8f * u);
    back.lineTo(8.2f * u, 4.8f * u);
    back.lineTo(13.2f * u, 4.8f * u);
    back.lineTo(13.2f * u, 13.6f * u);
    back.closePath();

    g2.setColor(BACK_FILL);
    g2.fill(back);

    // Front open flap
    final var front = new GeneralPath();
    front.moveTo(1.2f * u, 13.6f * u);
    front.lineTo(3.4f * u, 6.6f * u);
    front.lineTo(15.0f * u, 6.6f * u);
    front.lineTo(13.0f * u, 13.6f * u);
    front.closePath();

    g2.setColor(FRONT_FILL);
    g2.fill(front);
  }
}
