/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.icons;

import java.awt.Graphics2D;

public class TunnelIcon extends BaseIcon {
  @Override
  protected void paintIcon(Graphics2D g2) {
    final int[] xs = {scale(1), scale(4), scale(14), scale(14), scale(4)};
    final int[] ys = {scale(8), scale(4), scale(4), scale(12), scale(12)};
    g2.drawPolygon(xs, ys, xs.length);
  }
}
