/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.soc.vga;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VgaStateTest {
  // Addresses above 127 are boxed into a new Integer each time, so an identity check sees the same address as a change.

  @Test
  void settingTheSameStartAddressIsNotAChange() {
    final var state = new VgaState();

    assertTrue(state.setStartAddress(0x4000));
    assertFalse(state.setStartAddress(0x4000));
  }

  @Test
  void settingTheSameBufferAddressIsNotAChange() {
    final var state = new VgaState();

    assertTrue(state.setVgaBufferStartAddress(0x8000));
    assertFalse(state.setVgaBufferStartAddress(0x8000));
  }
}
