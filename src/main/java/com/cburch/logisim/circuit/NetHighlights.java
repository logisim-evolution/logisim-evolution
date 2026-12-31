/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.circuit;

import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.instance.Instance;

import java.awt.Color;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Tracks runtime net highlights per {@link CircuitState} by mapping wire endpoint locations to
 * {@link NetColor NetColors}, avoiding storing attributes on immutable {@link Wire} objects (which are
 * recreated on splits/merges).
 */
public class NetHighlights {
  static final NetColor[] DEFAULT_PALETTE = {
      new NetColor(new Color(0, 120, 140), new Color(0, 215, 240)),     // cyan
      new NetColor(new Color(95, 25, 145), new Color(185, 95, 255)),    // purple
      new NetColor(new Color(155, 35, 105), new Color(255, 140, 205)),  // magenta
      new NetColor(new Color(145, 110, 0), new Color(235, 190, 0)),     // gold
      new NetColor(new Color(65, 85, 105), new Color(135, 155, 190)),   // slate / steel
      new NetColor(new Color(110, 60, 25), new Color(205, 135, 80)),    // brown / tan
  };

  private final Map<Location, NetColor> locationColors = new HashMap<>();

  public boolean isEmpty() {
    return locationColors.isEmpty();
  }

  private static NetColor nextColor(NetColor current, boolean isReverse) {
    if (current == null)
      return isReverse ? DEFAULT_PALETTE[DEFAULT_PALETTE.length - 1] : DEFAULT_PALETTE[0];

    int idx = -1;
    for (int i = 0; i < DEFAULT_PALETTE.length; i++) {
      if (DEFAULT_PALETTE[i].equals(current)) {
        idx = i;
        break;
      }
    }

    final int nextIdx = isReverse ? idx - 1 : idx + 1;
    if (idx == -1 || nextIdx < 0 || nextIdx >= DEFAULT_PALETTE.length) return null;
    return DEFAULT_PALETTE[nextIdx];
  }

  public NetColor getColorAt(Location pt) {
    return locationColors.get(pt);
  }

  Map<Location, NetColor> getLocationColors() {
    return Collections.unmodifiableMap(locationColors);
  }

  void replaceAll(Map<Location, NetColor> refreshed) {
    locationColors.clear();
    locationColors.putAll(refreshed);
  }

  /**
   * Cycles the highlight color of the wire's net (forward or reserve through {@link #DEFAULT_PALETTE},
   * then back to unhighlighted) and propagates the result up and down through connected subcircuit
   * instances in the simulation hierarchy.
   */
  public static void toggleHierarchy(Map<CircuitState, NetHighlights> highlightsByState, CircuitState state, Wire wire, boolean isReverse) {
    if (state == null || wire == null) return;
    final Set<Location> netPoints = state.getCircuit().getWireSet(wire).getPoints();
    if (netPoints.isEmpty()) return;

    final NetHighlights netHighlights = highlightsByState.get(state);
    final NetColor current = netHighlights != null ? netHighlights.findColor(netPoints) : null;
    applyColorToHierarchy(highlightsByState, state, netPoints, nextColor(current, isReverse), new HashMap<>());
  }

  private static void applyColorToHierarchy(Map<CircuitState, NetHighlights> highlightsByState, CircuitState state,
                                            Set<Location> netPoints, NetColor newColor, Map<CircuitState, Set<Location>> visited) {
    // Track visited net points per state to avoid bouncing indefinitely between parent and child
    if (netPoints.isEmpty() || !visited.computeIfAbsent(state, k -> new HashSet<>()).addAll(netPoints)) return;

    if (newColor == null) {
      final NetHighlights netHighlights = highlightsByState.get(state);
      if (netHighlights != null) {
        netHighlights.setColor(netPoints, null);
        if (netHighlights.isEmpty()) highlightsByState.remove(state);
      }
    } else {
      highlightsByState.computeIfAbsent(state, k -> new NetHighlights()).setColor(netPoints, newColor);
    }
    if (state.isSubstate())
      propagateAcrossSubcircuit(highlightsByState, state.getParentState(), state.getSubcircuit(), netPoints, true, newColor, visited);

    for (final CircuitState child : state.getSubstates()) {
      propagateAcrossSubcircuit(highlightsByState, child, child.getSubcircuit(), netPoints, false, newColor, visited);
    }
  }

  private static void propagateAcrossSubcircuit(Map<CircuitState, NetHighlights> highlightsByState, CircuitState targetState, Component subcircuitComp,
                                                Set<Location> netPoints, boolean toParent, NetColor newColor, Map<CircuitState, Set<Location>> visited) {
    if (targetState == null || subcircuitComp == null) return;

    // Subcircuit end i maps 1-to-1 to pin i (same assumption as SubcircuitFactory.propagate)
    final Instance[] pins = ((CircuitAttributes) subcircuitComp.getAttributeSet()).getPinInstances();
    final Circuit targetCirc = targetState.getCircuit();

    for (int i = 0; i < pins.length; i++) {
      final Location pinLoc = pins[i].getLocation();
      final Location portLoc = subcircuitComp.getEnd(i).getLocation();

      final Location sourceLoc = toParent ? pinLoc : portLoc;
      final Location targetLoc = toParent ? portLoc : pinLoc;

      if (!netPoints.contains(sourceLoc)) continue;

      final Collection<Wire> connectedWires = targetCirc.getWires(targetLoc);
      if (!connectedWires.isEmpty()) {
        final Set<Location> connectedNetPoints = targetCirc.getWireSet(connectedWires.iterator().next()).getPoints();
        applyColorToHierarchy(highlightsByState, targetState, connectedNetPoints, newColor, visited);
      }
    }
  }

  private NetColor findColor(Collection<Location> netPoints) {
    for (final Location pt : netPoints) {
      final NetColor color = locationColors.get(pt);
      if (color != null) return color;
    }
    return null;
  }

  private void setColor(Collection<Location> netPoints, NetColor color) {
    if (color == null) {
      locationColors.keySet().removeAll(netPoints);
    } else {
      for (final Location pt : netPoints) {
        locationColors.put(pt, color);
      }
    }
  }
}
