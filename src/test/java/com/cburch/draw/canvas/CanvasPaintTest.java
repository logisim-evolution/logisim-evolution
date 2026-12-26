/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.draw.canvas;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import com.cburch.logisim.prefs.AppPreferences;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import org.junit.jupiter.api.Test;

class CanvasPaintTest {

  /** An antialiased clearRect() of the whole canvas is very slow on Linux. */
  @Test
  void backgroundIsClearedBeforeAntialiasingIsEnabled() {
    final var antialiasing = AppPreferences.AntiAliassing.getBoolean();
    AppPreferences.AntiAliassing.setBoolean(true);
    try {
      final var g = mock(Graphics2D.class);

      new Canvas().paintBackground(g);

      final var order = inOrder(g);
      order.verify(g).clearRect(anyInt(), anyInt(), anyInt(), anyInt());
      order.verify(g).setRenderingHint(eq(RenderingHints.KEY_ANTIALIASING), any());
    } finally {
      AppPreferences.AntiAliassing.setBoolean(antialiasing);
    }
  }
}
