/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.std.ttl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cburch.logisim.prefs.AppPreferences;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class Ttl7430HdlGeneratorTest {

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  @ParameterizedTest
  @CsvSource({
    "VHDL,Y <= NOT (A AND B AND C AND D AND E AND F AND G AND H);",
    "Verilog,assign Y = ~(A&B&C&D&E&F&G&H);"})
  void ttl7430EmitsAWellFormedNand(String hdlType, String expected) {
    AppPreferences.HdlType.set(hdlType);
    final var lines = new Ttl7430HdlGenerator().getModuleFunctionality(null, null).get();

    assertEquals(
        List.of(expected), lines.stream().map(line -> line.trim().replaceAll("\\s+", " ")).toList());
  }
}
