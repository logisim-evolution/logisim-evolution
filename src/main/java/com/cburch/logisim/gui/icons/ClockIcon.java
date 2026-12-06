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
import java.awt.geom.Rectangle2D;

public class ClockIcon extends BaseIcon {
  private final Direction facing;

  public ClockIcon(Direction facing) {
    this.facing = facing;
  }

  @Override
  protected void paintIcon(Graphics2D g2) {
    final var border = new Rectangle2D.Double(scale(2.0), scale(2.0), scale(11.0), scale(11.0));
    g2.draw(border);
    g2.setColor(Value.TRUE.getColor());
    final int[] xs = {scale(4), scale(4), scale(7), scale(7), scale(11), scale(11)};
    final int[] ys = {scale(8), scale(5), scale(5), scale(10), scale(10), scale(8)};
    g2.drawPolyline(xs, ys, xs.length);

    double dotX = border.getCenterX();
    double dotY = border.getCenterY();
    if (facing == Direction.WEST) {
      dotX = border.getMinX();
    } else if (facing == Direction.NORTH) {
      dotY = border.getMinY();
    } else if (facing == Direction.SOUTH) {
      dotY = border.getMaxY();
    } else {
      dotX = border.getMaxX();
    }
    final double diameter = scale(3.0);
    final double radius = diameter / 2;
    g2.fill(new Ellipse2D.Double(dotX - radius, dotY - radius, diameter, diameter));
  }
}
