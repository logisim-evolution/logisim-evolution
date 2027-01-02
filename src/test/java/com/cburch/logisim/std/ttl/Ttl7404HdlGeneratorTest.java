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

import com.cburch.logisim.fpga.hdlgenerator.AbstractHdlGeneratorFactory;
import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.prefs.AppPreferences;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** HDL text for the hex inverters 7404, 7414 and 7419, which share one generator. */
class Ttl7404HdlGeneratorTest {

  private static final int NR_OF_GATES = 6;

  private final String originalHdlType = AppPreferences.HdlType.get();

  @AfterEach
  void restoreHdlType() {
    AppPreferences.HdlType.set(originalHdlType);
  }

  @Test
  void vhdlAssignsEveryInvertedInput() {
    AppPreferences.HdlType.set(HdlGeneratorFactory.VHDL);

    for (final var chip : List.of(new Ttl7404(), new Ttl7414(), new Ttl7419())) {
      final var hdl = functionality(chip);
      for (var gate = 0; gate < NR_OF_GATES; gate++) {
        final var expected = String.format("gateO%d <= NOT (gateA%d);", gate, gate);
        assertTrue(containsIgnoringCase(hdl, expected), chip.getName() + ": " + hdl);
      }
    }
  }

  @Test
  void verilogAssignsEveryInvertedInput() {
    AppPreferences.HdlType.set(HdlGeneratorFactory.VERILOG);

    for (final var chip : List.of(new Ttl7404(), new Ttl7414(), new Ttl7419())) {
      final var hdl = functionality(chip);
      for (var gate = 0; gate < NR_OF_GATES; gate++) {
        final var expected = String.format("assign gateO%d = ~(gateA%d);", gate, gate);
        assertTrue(hdl.contains(expected), chip.getName() + ": " + hdl);
      }
    }
  }

  private static String functionality(AbstractTtlGate chip) {
    final var attrs = chip.createAttributeSet();
    final var generator = (AbstractHdlGeneratorFactory) chip.getHDLGenerator(attrs);
    final var hdl = String.join("\n", generator.getModuleFunctionality(null, attrs).get());
    return hdl.replaceAll("\\s+", " ");
  }
}
