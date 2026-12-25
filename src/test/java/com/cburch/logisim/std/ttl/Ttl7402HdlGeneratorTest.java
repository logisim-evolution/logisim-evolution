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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.data.Value;
import com.cburch.logisim.fpga.designrulecheck.Net;
import com.cburch.logisim.fpga.designrulecheck.Netlist;
import com.cburch.logisim.fpga.designrulecheck.netlistComponent;
import com.cburch.logisim.fpga.hdlgenerator.AbstractHdlGeneratorFactory;
import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** HDL port mapping of the 7402, whose outputs are on the other side of the inputs than on a 7400. */
class Ttl7402HdlGeneratorTest {

  // Port indices of the gates 1A 1B 1Y to 4A 4B 4Y, that is the pins 2 3 1, 5 6 4, 8 9 10, 11 12 13.
  private static final int[] INPUT_A = {1, 4, 6, 9};
  private static final int[] INPUT_B = {2, 5, 7, 10};
  private static final int[] OUTPUT = {0, 3, 8, 11};

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  @ParameterizedTest
  @ValueSource(strings = {HdlGeneratorFactory.VHDL, HdlGeneratorFactory.VERILOG})
  void gatesAreConnectedToTheirPins(String hdlType) {
    AppPreferences.HdlType.set(hdlType);

    final var ports = portMap(new Ttl7402());

    for (var gate = 0; gate < OUTPUT.length; gate++) {
      assertEquals("s_logisimNet" + INPUT_A[gate], ports.get("gateA" + gate));
      assertEquals("s_logisimNet" + INPUT_B[gate], ports.get("gateB" + gate));
      assertEquals("s_logisimNet" + OUTPUT[gate], ports.get("gateO" + gate));
    }
  }

  @Test
  void simulationUsesTheSamePins() {
    final var chip = new Ttl7402();

    for (var gate = 0; gate < OUTPUT.length; gate++) {
      for (var inputs = 0; inputs < 4; inputs++) {
        final var state = new TtlTestInstanceState(chip, false);
        state.setPortValue(INPUT_A[gate], (inputs & 1) == 0 ? Value.FALSE : Value.TRUE);
        state.setPortValue(INPUT_B[gate], (inputs & 2) == 0 ? Value.FALSE : Value.TRUE);
        chip.propagateTtl(state);
        assertEquals(inputs == 0 ? Value.TRUE : Value.FALSE, state.getPortValue(OUTPUT[gate]));
      }
    }
  }

  /** Connects every port of the chip to a net with the number of the port. */
  private static Map<String, String> portMap(AbstractTtlGate chip) {
    final var attrs = chip.createAttributeSet();
    final Component component = chip.createComponent(Location.create(0, 0, false), attrs);
    final var netlist = mock(Netlist.class);
    final var netlistComponent = new netlistComponent(component);
    for (var port = 0; port < netlistComponent.nrOfEnds(); port++) {
      final var net = new Net(Location.create(0, 0, false), 1);
      netlistComponent.getEnd(port).get((byte) 0).setParentNet(net, (byte) 0);
      when(netlist.getNetId(net)).thenReturn(port);
    }
    final var generator = (AbstractHdlGeneratorFactory) chip.getHDLGenerator(attrs);
    return generator.getPortMap(netlist, netlistComponent);
  }
}
