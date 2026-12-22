/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.icons;

import java.awt.Color;
import java.awt.Graphics2D;

public class PowerOnResetIcon extends BaseIcon {
  @Override
  protected void paintIcon(Graphics2D g2) {
    g2.drawPolyline(
        new int[] {scale(1), scale(1), scale(14)},
        new int[] {scale(1), scale(14), scale(14)},
        3);

    g2.setColor(Color.RED);
    g2.drawPolyline(
        new int[] {scale(2), scale(2), scale(7), scale(7), scale(13)},
        new int[] {scale(12), scale(4), scale(4), scale(12), scale(12)},
        5);
  }
}
