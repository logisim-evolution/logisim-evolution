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

public class BitExtenderIcon extends BaseIcon {
  @Override
  protected void paintIcon(Graphics2D g2) {
    final int[] xs = {scale(3), scale(7), scale(11), scale(11), scale(7), scale(3)};
    final int[] ys = {scale(5), scale(5), scale(2), scale(14), scale(11), scale(11)};
    g2.drawPolygon(xs, ys, xs.length);
  }
}
