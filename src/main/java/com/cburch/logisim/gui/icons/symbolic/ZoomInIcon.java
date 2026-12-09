/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.icons.symbolic;

import com.cburch.logisim.prefs.AppPreferences;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;

/** Scalable vector icon for Zoom In matching Logisim's ZoomIcon style. */
public class ZoomInIcon extends VectorBaseIcon {

  private static final Color HANDLE_COLOR = new Color(139, 69, 19);

  public ZoomInIcon() {
    super(16);
  }

  public ZoomInIcon(int baseSize) {
    super(baseSize);
  }

  @Override
  protected void paintSymbolic(Graphics2D g2, int size, Color color) {
    final float u = size / 16.0f;
    g2.setStroke(new BasicStroke(Math.max(1.2f, 1.5f * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

    final var lens = new Ellipse2D.Float(1f * u, 1f * u, 10f * u, 10f * u);
    g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 28));
    g2.fill(lens);

    g2.setColor(color);
    g2.draw(new Line2D.Float(4f * u, 6f * u, 8f * u, 6f * u));
    g2.draw(new Line2D.Float(6f * u, 4f * u, 6f * u, 8f * u));
    g2.draw(lens);

    final float xy = (float) (6.0 + Math.sqrt(12.5)) * u;
    final var handle = new GeneralPath();
    handle.moveTo(xy, xy);
    handle.lineTo(15f * u, 13f * u);
    handle.lineTo(13f * u, 15f * u);
    handle.closePath();
    g2.setColor(
        AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get())
            ? new Color(0xD4, 0x8B, 0x54)
            : HANDLE_COLOR);
    g2.fill(handle);
  }
}
