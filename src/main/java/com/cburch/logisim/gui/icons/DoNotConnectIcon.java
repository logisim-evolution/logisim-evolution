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
import java.awt.Color;
import java.awt.Graphics2D;

public class DoNotConnectIcon extends BaseIcon {
  @Override
  protected void paintIcon(Graphics2D g2) {
    g2.setStroke(new BasicStroke(scale(2.0f)));
    g2.drawLine(scale(2), scale(2), scale(14), scale(14));
    g2.drawLine(scale(2), scale(14), scale(14), scale(2));
    g2.setColor(Color.BLUE);
    g2.fillOval(scale(5), scale(5), scale(6), scale(6));
  }
}
