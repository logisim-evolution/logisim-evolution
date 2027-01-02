/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.std.ttl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cburch.logisim.fpga.designrulecheck.Netlist;
import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The registers of the TTL chips must be declared so that the generated HDL compiles. */
class TtlRegisterHdlGeneratorTest {

  // "next" is a reserved word in VHDL and cannot name a signal.
  private static final Pattern VHDL_NEXT_SIGNAL =
      Pattern.compile("\\bsignal\\s+next\\b", Pattern.CASE_INSENSITIVE);

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  static Stream<Arguments> registers() {
    return Stream.of(
        Arguments.of(new Ttl74165(), "reg [7:0] curState;"),
        Arguments.of(new Ttl74175(), "reg [3:0] curState;"),
        Arguments.of(new Ttl74273(), "reg [7:0] state;"),
        Arguments.of(new Ttl74374(), "reg [7:0] state;"),
        Arguments.of(new Ttl74377(), "reg [7:0] state;"));
  }

  static Stream<AbstractTtlGate> chips() {
    return registers().map(arguments -> (AbstractTtlGate) arguments.get()[0]);
  }

  @ParameterizedTest
  @MethodSource("chips")
  void vhdlUsesValidSignalNamesAndNoStrayQuotes(AbstractTtlGate chip) {
    final var hdl = architecture(chip, HdlGeneratorFactory.VHDL);

    assertFalse(VHDL_NEXT_SIGNAL.matcher(hdl).find(), hdl);
    assertFalse(hdl.contains(";\")"), hdl);
  }

  @ParameterizedTest
  @MethodSource("registers")
  void verilogDeclaresTheStateAssignedInTheAlwaysBlockAsReg(
      AbstractTtlGate chip, String declaration) {
    final var hdl = architecture(chip, HdlGeneratorFactory.VERILOG);

    assertTrue(hdl.contains(declaration), hdl);
  }

  private static String architecture(AbstractTtlGate chip, String hdlType) {
    AppPreferences.HdlType.set(hdlType);
    final var nets = mock(Netlist.class);
    when(nets.projName()).thenReturn("ttl-register-test");
    final var attrs = chip.createAttributeSet();
    return String.join(
        "\n", chip.getHDLGenerator(attrs).getArchitecture(nets, attrs, "TTL_" + chip.getName()));
  }
}
