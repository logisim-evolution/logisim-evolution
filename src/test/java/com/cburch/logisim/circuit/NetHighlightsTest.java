/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.circuit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cburch.logisim.comp.Component;
import com.cburch.logisim.comp.EndData;
import com.cburch.logisim.data.AttributeSet;
import com.cburch.logisim.data.BitWidth;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.data.Value;
import com.cburch.logisim.file.Loader;
import com.cburch.logisim.file.LogisimFile;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.std.wiring.Pin;
import org.junit.jupiter.api.Test;
import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class NetHighlightsTest {

  private static final class Fixture {
    private final LogisimFile file;
    private final Project project;
    private final Circuit circuit;

    private Fixture() {
      file = LogisimFile.createNew(new Loader(null), null);
      project = new Project(file);
      circuit = file.getMainCircuit();
      circuit.setProject(project);
      project.setCurrentCircuit(circuit);
    }
  }

  private static void add(Circuit circuit, Component component) {
    final var mutation = new CircuitMutation(circuit);
    mutation.add(component);
    mutation.execute();
  }

  @Test
  void testNetColorEqualityAndHashCode() {
    final Color low = new Color(10, 20, 30);
    final Color high = new Color(110, 120, 130);
    final Color bus = new Color(5, 10, 15);

    final NetColor c1 = new NetColor(low, high, bus);
    final NetColor c2 = new NetColor(new Color(10, 20, 30), new Color(110, 120, 130), new Color(5, 10, 15));

    assertEquals(low, c1.getLow());
    assertEquals(high, c1.getHigh());
    assertEquals(bus, c1.getBus());
    assertEquals(c1, c2);
    assertEquals(c1.hashCode(), c2.hashCode());
    assertNotEquals(c1, new NetColor(Color.BLACK, high, bus));
    assertEquals(low, new NetColor(low, high).getBus());
  }

  @Test
  void testValueGetColorPreservesSpecialStates() {
    final Color low = new Color(0, 120, 140);
    final Color high = new Color(0, 215, 240);
    final Color bus = new Color(20, 30, 40);

    assertEquals(low, Value.FALSE.getColor(low, high, bus));
    assertEquals(high, Value.TRUE.getColor(low, high, bus));
    assertEquals(bus, Value.createKnown(4, 0b1010).getColor(low, high, bus));
    assertEquals(Value.errorColor, Value.ERROR.getColor(low, high, bus));
    assertEquals(Value.errorColor, Value.createError(BitWidth.create(4)).getColor(low, high, bus));
    assertEquals(Value.nilColor, Value.NIL.getColor(low, high, bus));
    assertEquals(Value.unknownColor, Value.UNKNOWN.getColor(low, high, bus));
  }

  @Test
  void testNetColorResolveColor() {
    final Color low = new Color(0, 120, 140);
    final Color high = new Color(0, 215, 240);
    final Color bus = new Color(20, 30, 40);
    final NetColor color = new NetColor(low, high, bus);

    // When showState is false, always returns Color.BLACK
    assertEquals(Color.BLACK, NetColor.resolveColor(color, Value.TRUE, false));
    assertEquals(Color.BLACK, NetColor.resolveColor(color, Value.FALSE, false));
    assertEquals(Color.BLACK, NetColor.resolveColor(null, Value.TRUE, false));

    // When showState is true and custom net color is provided
    assertEquals(high, NetColor.resolveColor(color, Value.TRUE, true));
    assertEquals(low, NetColor.resolveColor(color, Value.FALSE, true));
    assertEquals(bus, NetColor.resolveColor(color, Value.createKnown(4, 0b1010), true));
    assertEquals(Value.errorColor, NetColor.resolveColor(color, Value.ERROR, true));
    assertEquals(Value.nilColor, NetColor.resolveColor(color, Value.NIL, true));
    assertEquals(Value.unknownColor, NetColor.resolveColor(color, Value.UNKNOWN, true));

    // When color is null, falls back dynamically to Logisim's default Value colors
    assertEquals(Value.trueColor, NetColor.resolveColor(null, Value.TRUE, true));
    assertEquals(Value.falseColor, NetColor.resolveColor(null, Value.FALSE, true));
    assertEquals(Value.multiColor, NetColor.resolveColor(null, Value.createKnown(4, 0b1010), true));
  }

  @Test
  void testToggleHierarchyForwardAndBackwardCycle() {
    final Fixture fixture = new Fixture();
    final Location p1 = Location.create(100, 100, true);
    final Location p2 = Location.create(140, 100, true);
    final Wire wire = Wire.create(p1, p2);
    add(fixture.circuit, wire);

    final CircuitState state = CircuitState.createRootState(fixture.project, fixture.circuit, Thread.currentThread());
    final Map<CircuitState, NetHighlights> highlightsByState = new HashMap<>();

    // Forward through entire palette and back to unhighlighted (entry removed)
    for (final NetColor expected : NetHighlights.DEFAULT_PALETTE) {
      NetHighlights.toggleHierarchy(highlightsByState, state, wire, false);
      assertFalse(highlightsByState.isEmpty());
      assertEquals(expected, highlightsByState.get(state).getColorAt(p1));
      assertEquals(expected, highlightsByState.get(state).getColorAt(p2));
    }
    NetHighlights.toggleHierarchy(highlightsByState, state, wire, false);
    assertTrue(highlightsByState.isEmpty());

    // Reverse starts at the last palette color and wraps back to empty
    for (int i = NetHighlights.DEFAULT_PALETTE.length - 1; i >= 0; i--) {
      NetHighlights.toggleHierarchy(highlightsByState, state, wire, true);
      assertEquals(NetHighlights.DEFAULT_PALETTE[i], highlightsByState.get(state).getColorAt(p1));
    }
    NetHighlights.toggleHierarchy(highlightsByState, state, wire, true);
    assertTrue(highlightsByState.isEmpty());
  }

  @Test
  void testToggleHierarchyPropagatesAndIsolatesSubcircuitInstances() {
    final Fixture fixture = new Fixture();
    final Circuit child = new Circuit("child", fixture.file, fixture.project);
    fixture.file.addCircuit(child);

    final Component input = Pin.FACTORY.createComponent(Location.create(100, 100, true), Pin.FACTORY.createAttributeSet());
    final AttributeSet outputAttrs = Pin.FACTORY.createAttributeSet();
    outputAttrs.setValue(Pin.ATTR_TYPE, Pin.OUTPUT);
    final Component output = Pin.FACTORY.createComponent(Location.create(140, 100, true), outputAttrs);
    final Wire childWire = Wire.create(input.getLocation(), output.getLocation());
    add(child, input);
    add(child, output);
    add(child, childWire);

    final SubcircuitFactory subFactory = child.getSubcircuitFactory();
    final Component child1 = subFactory.createComponent(Location.create(200, 100, true), subFactory.createAttributeSet());
    final Component child2 = subFactory.createComponent(Location.create(200, 200, true), subFactory.createAttributeSet());
    add(fixture.circuit, child1);
    add(fixture.circuit, child2);

    final Location child1InputLoc = child1.getEnds().stream().filter(EndData::isInput).findFirst().orElseThrow().getLocation();
    final Location child2InputLoc = child2.getEnds().stream().filter(EndData::isInput).findFirst().orElseThrow().getLocation();
    final Wire mainWire1 = Wire.create(Location.create(child1InputLoc.getX() - 40, child1InputLoc.getY(), true), child1InputLoc);
    final Wire mainWire2 = Wire.create(Location.create(child2InputLoc.getX() - 40, child2InputLoc.getY(), true), child2InputLoc);
    add(fixture.circuit, mainWire1);
    add(fixture.circuit, mainWire2);

    final CircuitState rootState = CircuitState.createRootState(fixture.project, fixture.circuit, Thread.currentThread());
    rootState.getPropagator().propagate();
    rootState.getPropagator().propagate();

    final CircuitState subState1 = subFactory.getSubstate(rootState, child1);
    final CircuitState subState2 = subFactory.getSubstate(rootState, child2);
    final Map<CircuitState, NetHighlights> highlightsByState = new HashMap<>();

    // Highlight from parent into child; child2 must stay untouched
    NetHighlights.toggleHierarchy(highlightsByState, rootState, mainWire1, false);
    assertEquals(NetHighlights.DEFAULT_PALETTE[0], highlightsByState.get(rootState).getColorAt(child1InputLoc));
    assertEquals(NetHighlights.DEFAULT_PALETTE[0], highlightsByState.get(subState1).getColorAt(input.getLocation()));
    assertEquals(NetHighlights.DEFAULT_PALETTE[0], highlightsByState.get(subState1).getColorAt(output.getLocation()));
    assertNull(highlightsByState.get(rootState).getColorAt(child2InputLoc));
    assertNull(highlightsByState.get(subState2));

    // Toggle from inside child1; change must propagate back up to parent
    NetHighlights.toggleHierarchy(highlightsByState, subState1, childWire, false);
    assertEquals(NetHighlights.DEFAULT_PALETTE[1], highlightsByState.get(subState1).getColorAt(input.getLocation()));
    assertEquals(NetHighlights.DEFAULT_PALETTE[1], highlightsByState.get(rootState).getColorAt(child1InputLoc));
    assertNull(highlightsByState.get(subState2));

    // Reverse toggle twice from parent removes highlight from both parent and child1
    NetHighlights.toggleHierarchy(highlightsByState, rootState, mainWire1, true);
    assertEquals(NetHighlights.DEFAULT_PALETTE[0], highlightsByState.get(subState1).getColorAt(input.getLocation()));
    NetHighlights.toggleHierarchy(highlightsByState, rootState, mainWire1, true);
    assertTrue(highlightsByState.isEmpty());
  }

  @Test
  void testNetHighlightsReplaceAll() {
    final Fixture fixture = new Fixture();
    final Location p1 = Location.create(100, 100, true);
    final Location p2 = Location.create(140, 100, true);
    final Location p3 = Location.create(200, 200, true);
    final Wire wire = Wire.create(p1, p2);
    add(fixture.circuit, wire);

    final CircuitState state = CircuitState.createRootState(fixture.project, fixture.circuit, Thread.currentThread());
    final Map<CircuitState, NetHighlights> highlightsByState = new HashMap<>();
    NetHighlights.toggleHierarchy(highlightsByState, state, wire, false);

    final NetHighlights highlights = highlightsByState.get(state);
    assertEquals(NetHighlights.DEFAULT_PALETTE[0], highlights.getColorAt(p1));

    highlights.replaceAll(Map.of(p3, NetHighlights.DEFAULT_PALETTE[2]));
    assertNull(highlights.getColorAt(p1));
    assertEquals(NetHighlights.DEFAULT_PALETTE[2], highlights.getColorAt(p3));
  }

  @Test
  void testWireSetGetPoints() {
    assertTrue(WireSet.EMPTY.getPoints().isEmpty());

    final Location a = Location.create(0, 0, false);
    final Location b = Location.create(20, 0, false);
    final Location c = Location.create(20, 40, false);

    final Wire w1 = Wire.create(a, b);
    final Wire w2 = Wire.create(b, c);

    final WireSet wireSet = new WireSet(Set.of(w1, w2));
    assertEquals(Set.of(a, b, c), wireSet.getPoints());
    assertThrows(UnsupportedOperationException.class, () -> wireSet.getPoints().add(a));
  }
}
