/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.std.ttl;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** HDL text for the 74283 4-bit adder. */
class Ttl74283HdlGeneratorTest {

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  @Test
  void vhdlAddsAllBitsAndCarriesOut() {
    final var hdl = functionality(HdlGeneratorFactory.VHDL);

    assertTrue(hdl.contains("oppA <= \"0\"&A4&A3&A2&A1;"), hdl);
    assertTrue(hdl.contains("oppB <= \"0\"&B4&B3&B2&B1;"), hdl);
    assertTrue(hdl.contains("Cout <= result(4);"), hdl);
  }

  @Test
  void verilogAddsAllBitsAndCarriesOut() {
    final var hdl = functionality(HdlGeneratorFactory.VERILOG);

    assertTrue(hdl.contains("assign oppA = {A4, A3, A2, A1};"), hdl);
    assertTrue(hdl.contains("assign oppB = {B4, B3, B2, B1};"), hdl);
    assertTrue(hdl.contains("assign result = oppA + oppB + Cin;"), hdl);
    // result is five bits wide, so the carry is its top bit.
    assertTrue(hdl.contains("assign Cout = result[4];"), hdl);
  }

  private static String functionality(String hdlType) {
    AppPreferences.HdlType.set(hdlType);
    final var attrs = new Ttl74283().createAttributeSet();
    final var hdl =
        String.join("\n", new Ttl74283HdlGenerator().getModuleFunctionality(null, attrs).get());
    return hdl.replaceAll("\\s+", " ");
  }
}
