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
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class Ttl7442HdlGeneratorTest {

  private static final Pattern VERILOG_LINE =
      Pattern.compile("assign\\s+O(\\d)\\s+=\\s+~\\(\\s*(.+?)\\s*\\);");
  private static final Pattern VHDL_LINE =
      Pattern.compile(
          "O\\d <= NOT \\((?:NOT \\([A-D]\\)|[A-D])(?: AND (?:NOT \\([A-D]\\)|[A-D])){3}\\);",
          Pattern.CASE_INSENSITIVE);

  // Input code (D C B A) that pulls each output O0..O9 low, as in Ttl7442.propagateTtl().
  private static final int[] BCD = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9};
  private static final int[] EXCESS3 = {3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
  private static final int[] GRAY = {2, 6, 7, 5, 4, 12, 13, 15, 14, 10};

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  @ParameterizedTest
  @CsvSource({"false,false", "true,false", "false,true"})
  void verilogDecodesEveryInputCodeLikeTheSimulator(boolean excess3, boolean gray) {
    final var lines = functionality(HdlGeneratorFactory.VERILOG, excess3, gray);
    final var expected = gray ? GRAY : excess3 ? EXCESS3 : BCD;

    assertEquals(10, lines.size());
    for (var out = 0; out < 10; out++) {
      final var matcher = VERILOG_LINE.matcher(lines.get(out));
      assertTrue(matcher.matches(), lines.get(out));
      assertEquals(out, Integer.parseInt(matcher.group(1)));
      for (var code = 0; code < 16; code++) {
        assertEquals(
            code == expected[out], minterm(matcher.group(2), code), lines.get(out) + " @" + code);
      }
    }
  }

  @ParameterizedTest
  @CsvSource({"false,false", "true,false", "false,true"})
  void vhdlEmitsOneWellFormedAssignmentPerOutput(boolean excess3, boolean gray) {
    final var lines = functionality(HdlGeneratorFactory.VHDL, excess3, gray);

    assertEquals(10, lines.size());
    for (final var line : lines) {
      assertTrue(VHDL_LINE.matcher(line).matches(), line);
    }
  }

  /** Evaluates a Verilog product term such as {@code ~(D) & C & ~(B) & A} for code DCBA. */
  private static boolean minterm(String term, int code) {
    var result = true;
    for (final var factor : term.split("&")) {
      final var literal = factor.trim();
      final var negated = literal.startsWith("~(");
      final var name = negated ? literal.substring(2, literal.length() - 1).trim() : literal;
      final var bit = (code >> "ABCD".indexOf(name)) & 1;
      assertTrue("ABCD".indexOf(name) >= 0 && name.length() == 1, literal);
      result &= negated ? bit == 0 : bit == 1;
    }
    return result;
  }

  private static List<String> functionality(String hdlType, boolean excess3, boolean gray) {
    AppPreferences.HdlType.set(hdlType);
    return new Ttl7442HdlGenerator(excess3, gray).getModuleFunctionality(null, null).get().stream()
        .flatMap(String::lines)
        .map(Ttl7442HdlGeneratorTest::normalize)
        .filter(line -> !line.isEmpty())
        .toList();
  }

  private static String normalize(String line) {
    return line.trim().replaceAll("\\s+", " ").replace("( ", "(").replace(" )", ")");
  }
}
