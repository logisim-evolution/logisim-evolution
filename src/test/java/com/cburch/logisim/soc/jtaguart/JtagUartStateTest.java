/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.soc.jtaguart;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JtagUartStateTest {
  // Thresholds above 127 are boxed into a new Integer each time, so an identity check sees the same value as a change.

  @Test
  void settingTheSameWriteThresholdIsNotAChange() {
    final var state = new JtagUartState();

    assertTrue(state.setWriteIrqThreshold(200));
    assertFalse(state.setWriteIrqThreshold(200));
  }

  @Test
  void settingTheSameReadThresholdIsNotAChange() {
    final var state = new JtagUartState();

    assertTrue(state.setReadIrqThreshold(200));
    assertFalse(state.setReadIrqThreshold(200));
  }
}
