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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cburch.logisim.data.Location;
import com.cburch.logisim.fpga.designrulecheck.Net;
import com.cburch.logisim.fpga.designrulecheck.Netlist;
import com.cburch.logisim.fpga.designrulecheck.netlistComponent;
import com.cburch.logisim.fpga.hdlgenerator.AbstractHdlGeneratorFactory;
import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Generated HDL of the TTL chips that have two independent clock pins. */
class TtlTwoClocksHdlGeneratorTest {

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  static Stream<AbstractTtlGate> chipsWithTwoClocks() {
    return Stream.of(
        new Ttl7474(),
        new Ttl7476(),
        new Ttl74107(),
        new Ttl74393(),
        new Ttl74594(),
        new Ttl74595());
  }

  @ParameterizedTest
  @MethodSource("chipsWithTwoClocks")
  void vhdlEntityDeclaresBothClocksAsSingleBits(AbstractTtlGate chip) {
    AppPreferences.HdlType.set(HdlGeneratorFactory.VHDL);
    final var attrs = chip.createAttributeSet();
    final var lines = generator(chip).getEntity(mock(Netlist.class), attrs, "chip");
    final var entity = String.join("\n", lines).replaceAll(" +", " ");

    for (final var port : List.of("clock", "clock2", "tick", "tick2")) {
      assertTrue(containsIgnoringCase(entity, " " + port + " : IN std_logic;"), entity);
    }
    assertTrue(containsIgnoringCase(entity, " );\nEND ENTITY chip;"), entity);
  }

  @ParameterizedTest
  @MethodSource("chipsWithTwoClocks")
  void verilogModuleDeclaresBothClocksAsSingleBits(AbstractTtlGate chip) {
    AppPreferences.HdlType.set(HdlGeneratorFactory.VERILOG);
    final var attrs = chip.createAttributeSet();
    final var lines = generator(chip).getArchitecture(mock(Netlist.class), attrs, "chip");
    final var module = String.join("\n", lines).replaceAll(" +", " ");

    for (final var port : List.of("clock", "clock2", "tick", "tick2")) {
      assertTrue(module.contains(" input " + port + ";"), module);
    }
  }

  @ParameterizedTest
  @MethodSource("chipsWithTwoClocks")
  void eachClockPinIsConnectedToItsOwnPort(AbstractTtlGate chip) {
    AppPreferences.HdlType.set(HdlGeneratorFactory.VERILOG);
    final var ports = portMap(chip);

    assertTrue(ports.get("clock").startsWith("logisimClockTree1["), ports.toString());
    assertTrue(ports.get("clock2").startsWith("logisimClockTree2["), ports.toString());
    assertEquals("1'b1", ports.get("tick"));
    assertEquals("1'b1", ports.get("tick2"));
  }

  @Test
  void clockWithItsOwnNameIsConnected() {
    AppPreferences.HdlType.set(HdlGeneratorFactory.VERILOG);
    final var ports = portMap(new Ttl744094());

    assertTrue(ports.get("CP").startsWith("logisimClockTree1["), ports.toString());
    assertEquals("1'b1", ports.get("tick"));
  }

  @Test
  void vhdlOf7474KeepsBothFlipFlopsApart() {
    AppPreferences.HdlType.set(HdlGeneratorFactory.VHDL);
    final var hdl = functionalityOf7474();

    assertTrue(containsIgnoringCase(hdl, "Q1 <= state1;"), hdl);
    assertTrue(containsIgnoringCase(hdl, "nQ1 <= not(state1);"), hdl);
    assertTrue(containsIgnoringCase(hdl, "Q2 <= state2;"), hdl);
    assertTrue(containsIgnoringCase(hdl, "nQ2 <= not(state2);"), hdl);
  }

  @Test
  void verilogOf7474UsesDeclaredTicksAndRegisters() {
    AppPreferences.HdlType.set(HdlGeneratorFactory.VERILOG);
    final var hdl = functionalityOf7474();
    final var attrs = new Ttl7474().createAttributeSet();
    final var lines =
        new Ttl7474HdlGenerator().getArchitecture(mock(Netlist.class), attrs, "chip");
    final var module = String.join("\n", lines).replaceAll(" +", " ");

    assertTrue(hdl.contains("assign next1 = tick == 1 ? D1 : state1;"), hdl);
    assertTrue(hdl.contains("assign next2 = tick2 == 1 ? D2 : state2;"), hdl);
    assertTrue(module.contains(" reg state1;"), module);
    assertTrue(module.contains(" reg state2;"), module);
  }

  private static AbstractHdlGeneratorFactory generator(AbstractTtlGate chip) {
    return (AbstractHdlGeneratorFactory) chip.getHDLGenerator(chip.createAttributeSet());
  }

  private static String functionalityOf7474() {
    final var attrs = new Ttl7474().createAttributeSet();
    final var lines = new Ttl7474HdlGenerator().getModuleFunctionality(null, attrs).get();
    return String.join("\n", lines).replaceAll(" +", " ");
  }

  /** Connects every clock pin of the chip to its own clock net, numbered from one. */
  private static Map<String, String> portMap(AbstractTtlGate chip) {
    final var netlist = mock(Netlist.class);
    final var hierarchy = List.of("main");
    when(netlist.getCurrentHierarchyLevel()).thenReturn(hierarchy);
    final var component =
        new netlistComponent(
            chip.createComponent(Location.create(100, 100, true), chip.createAttributeSet()));
    var clockId = 1;
    for (final var pin : chip.clockPinIndex(component)) {
      final var clock = new Net();
      when(netlist.getClockSourceId(hierarchy, clock, (byte) 0)).thenReturn(clockId++);
      component.getEnd(pin).get((byte) 0).setParentNet(clock, (byte) 0);
    }
    return generator(chip).getPortMap(netlist, component);
  }
}
