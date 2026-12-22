/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.icons;

import com.cburch.logisim.data.Direction;
import com.cburch.logisim.data.Value;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;

public class ProbeIcon extends BaseIcon {
  private final Direction facing;

  public ProbeIcon(Direction facing) {
    this.facing = facing;
  }

  @Override
  protected void paintIcon(Graphics2D g2) {
    final var outline = new Ellipse2D.Double(scale(1.0), scale(2.0), scale(12.0), scale(12.0));
    g2.draw(outline);
    g2.drawPolyline(
        new int[] {scale(4), scale(6), scale(8), scale(8)},
        new int[] {scale(9), scale(9), scale(6), scale(10)},
        4);
    g2.setColor(Value.TRUE.getColor());
    final double radius = scale(1.5);
    final double angle = facing.toRadians();
    final double dotX = outline.getCenterX() + outline.getWidth() / 2 * Math.cos(angle);
    final double dotY = outline.getCenterY() - outline.getHeight() / 2 * Math.sin(angle);
    g2.fill(new Ellipse2D.Double(dotX - radius, dotY - radius, 2 * radius, 2 * radius));
  }
}
