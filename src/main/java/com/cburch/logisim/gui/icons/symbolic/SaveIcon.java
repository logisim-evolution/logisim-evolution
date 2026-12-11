/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.icons.symbolic;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/** Scalable vector icon for Save (filled floppy disk). */
public class SaveIcon extends VectorBaseIcon {

  private static final Color BODY_FILL = new Color(0x4B, 0x62, 0x87);
  private static final Color LIGHT_FILL = new Color(0xEC, 0xF0, 0xF6);

  public SaveIcon() {
    super(16);
  }

  public SaveIcon(int baseSize) {
    super(baseSize);
  }

  @Override
  protected void paintSymbolic(Graphics2D g2, int size, Color color) {
    final float u = size / 16.0f;
    final boolean disabled = color.getAlpha() < 255;
    final Color bodyFill = disabled ? toDisabled(BODY_FILL) : BODY_FILL;
    final Color lightFill = disabled ? toDisabled(LIGHT_FILL) : LIGHT_FILL;

    // Floppy body with chamfered top-right corner
    final var body = new GeneralPath();
    body.moveTo(1.5f * u, 1.5f * u);
    body.lineTo(11.6f * u, 1.5f * u);
    body.lineTo(14.5f * u, 4.4f * u);
    body.lineTo(14.5f * u, 14.5f * u);
    body.lineTo(1.5f * u, 14.5f * u);
    body.closePath();

    g2.setColor(bodyFill);
    g2.fill(body);

    // Top metal shutter
    g2.setColor(lightFill);
    g2.fill(new Rectangle2D.Float(3.8f * u, 1.5f * u, 6.4f * u, 4.6f * u));
    g2.setColor(bodyFill);
    g2.setStroke(new BasicStroke(Math.max(1.0f, 1.1f * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g2.draw(new Line2D.Float(8.4f * u, 2.5f * u, 8.4f * u, 4.9f * u));

    // Bottom label
    g2.setColor(lightFill);
    g2.fill(new RoundRectangle2D.Float(3.6f * u, 8.6f * u, 8.8f * u, 5.9f * u, 1.2f * u, 1.2f * u));
    g2.setColor(bodyFill);
    g2.draw(new Line2D.Float(5.2f * u, 10.6f * u, 10.8f * u, 10.6f * u));
    g2.draw(new Line2D.Float(5.2f * u, 12.5f * u, 10.8f * u, 12.5f * u));
  }
}
