/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.std.ttl;

import static com.cburch.logisim.fpga.hdlgenerator.HdlText.containsIgnoringCase;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cburch.logisim.data.Value;
import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Generated HDL for the 74165 parallel-load 8-bit shift register. */
class Ttl74165HdlGeneratorTest {

  private static final int SH_LD = 0;
  private static final int[] P = {9, 10, 11, 12, 2, 3, 4, 5};

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  @Test
  void verilogUsesTheClockAndTickPorts() {
    final var hdl = functionality(HdlGeneratorFactory.VERILOG);

    assertTrue(hdl.contains("assign enable    = ~CKIh & tick;"), hdl);
    assertTrue(hdl.contains("always @(posedge clock)"), hdl);
  }

  @Test
  void vhdlLoadsWhileTheClockIsInhibited() {
    final var hdl = functionality(HdlGeneratorFactory.VHDL);

    assertTrue(containsIgnoringCase(hdl, "nextState <= parData when SHnLD = '0' else"), hdl);
    assertTrue(containsIgnoringCase(hdl, "curState when enable = '0' else"), hdl);
  }

  @Test
  void outputsAreMappedToTheSamePinsAsInTheSimulation() {
    final var chip = new Ttl74165();
    final var state = new TtlTestInstanceState(chip, false);
    for (final var pin : P) state.setPortValue(pin, Value.FALSE);
    state.setPortValue(P[7], Value.TRUE);
    state.setPortValue(SH_LD, Value.FALSE);
    chip.propagate(state);

    final var generator = new PortIds();
    assertEquals(Value.TRUE, state.getPortValue(generator.of("Q7")));
    assertEquals(Value.FALSE, state.getPortValue(generator.of("Q7n")));
  }

  private static String functionality(String hdlType) {
    AppPreferences.HdlType.set(hdlType);
    final var attrs = new Ttl74165().createAttributeSet();
    return String.join("\n", new Ttl74165HdlGenerator().getModuleFunctionality(null, attrs).get());
  }

  private static final class PortIds extends Ttl74165HdlGenerator {
    int of(String port) {
      return myPorts.getComponentPortId(port);
    }
  }
}
