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
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** HDL text for the 7447 BCD to 7-segment decoder with active-low outputs. */
class Ttl7447HdlGeneratorTest {

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  @Test
  void vhdlInvertsEverySegment() {
    final var hdl = functionality(HdlGeneratorFactory.VHDL);

    assertTrue(containsIgnoringCase(hdl, "WHEN (RBI='0') AND (bcd=x\"0\") ELSE NOT(segments);"), hdl);
  }

  @Test
  void verilogInvertsEverySegment() {
    final var hdl = functionality(HdlGeneratorFactory.VERILOG);

    // A logical "!" would reduce the seven segments to a single bit.
    assertTrue(hdl.contains("RBI == 0 && bcd == 0 ? 7'h7F : ~segments;"), hdl);
  }

  private static String functionality(String hdlType) {
    AppPreferences.HdlType.set(hdlType);
    final var attrs = new Ttl7447().createAttributeSet();
    final var hdl =
        String.join("\n", new Ttl7447HdlGenerator().getModuleFunctionality(null, attrs).get());
    return hdl.replaceAll("\\s+", " ");
  }
}
