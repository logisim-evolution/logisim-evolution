/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.std.gates;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cburch.logisim.data.BitWidth;
import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PlaHdlGeneratorFactoryTest {

  // Rows are written with the most significant bit first, as in the PLA editor.
  private static final String TABLE = """
      1x0 01
      011 10
      xx1 11
      """;

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  @Test
  void verilogDrivesTheResultFromAnAlwaysBlockWithMsbFirstLiterals() {
    assertEquals(
        List.of(
            "reg [1:0] s_result;",
            "always @(*)",
            "casez (index)",
            "3'b1?0: s_result = 2'b01;",
            "3'b011: s_result = 2'b10;",
            "3'b??1: s_result = 2'b11;",
            "default: s_result = 2'b0;",
            "endcase",
            "assign result = s_result;"),
        functionality(HdlGeneratorFactory.VERILOG, 3, 2, PlaTable.parse(TABLE)));
  }

  @Test
  void verilogWithoutRowsOutputsZero() {
    assertEquals(
        List.of(
            "reg [2:0] s_result;",
            "always @(*)",
            "casez (index)",
            "default: s_result = 3'b0;",
            "endcase",
            "assign result = s_result;"),
        functionality(HdlGeneratorFactory.VERILOG, 4, 3, new PlaTable(4, 3, "PLA")));
  }

  @Test
  void vhdlUsesTheSameBitOrder() {
    assertEquals(
        List.of(
            "result <= \"01\" WHEN std_match(Index, \"1-0\") ELSE",
            "\"10\" WHEN std_match(Index, \"011\") ELSE",
            "\"11\" WHEN std_match(Index, \"--1\") ELSE",
            "\"00\";"),
        functionality(HdlGeneratorFactory.VHDL, 3, 2, PlaTable.parse(TABLE)));
  }

  private static List<String> functionality(String hdlType, int inWidth, int outWidth, PlaTable table) {
    AppPreferences.HdlType.set(hdlType);
    final var attrs = Pla.FACTORY.createAttributeSet();
    attrs.setValue(Pla.ATTR_IN_WIDTH, BitWidth.create(inWidth));
    attrs.setValue(Pla.ATTR_OUT_WIDTH, BitWidth.create(outWidth));
    attrs.setValue(Pla.ATTR_TABLE, table);
    return new PlaHdlGeneratorFactory()
        .getModuleFunctionality(null, attrs).get().stream()
        .map(String::trim)
        .filter(line -> !line.isEmpty())
        .toList();
  }
}
