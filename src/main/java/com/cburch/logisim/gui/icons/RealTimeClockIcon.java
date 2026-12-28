/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.icons;

import java.awt.BasicStroke;
import java.awt.Graphics2D;

public class RealTimeClockIcon extends BaseIcon {
  @Override
  protected void paintIcon(Graphics2D g2) {
    g2.drawOval(scale(1), scale(1), scale(14), scale(14));

    g2.setStroke(new BasicStroke(scale(1.5f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g2.drawPolyline(
        new int[] {scale(5), scale(8), scale(10)},
        new int[] {scale(6), scale(9), scale(6)},
        3);
  }
}
