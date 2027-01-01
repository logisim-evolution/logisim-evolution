/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.circuit;

import com.cburch.logisim.data.Value;

import java.awt.Color;
import java.util.Objects;

/**
 * Color set {@code low}, {@code high}, {@code bus} for highlighting a net whilst keeping logic
 * levels distinguishable.
 */

public class NetColor {
  private final Color low;
  private final Color high;
  private final Color bus;

  public NetColor(Color low, Color high, Color bus) {
    this.low = low != null ? low : Value.falseColor;
    this.high = high != null ? high : Value.trueColor;
    this.bus = bus != null ? bus : Value.multiColor;
  }

  public NetColor(Color low, Color high) {
    this(low, high, low);
  }

  public Color getLow() {
    return low;
  }

  public Color getHigh() {
    return high;
  }

  public Color getBus() {
    return bus;
  }

  /**
   * Resolves the rendered color for a wire or port. Returns {@link Color#BLACK} when
   * {@code showState} is false, falls back to {@link Value#getColor()} when {@code color} is null,
   * and preserves Logisim's standard colors for error, nil, and unknown values.
   */
  public static Color resolveColor(NetColor color, Value value, boolean showState) {
    if (!showState) return Color.BLACK;
    return color != null ? value.getColor(color.low, color.high, color.bus) : value.getColor();
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;

    if (!(o instanceof NetColor other)) return false;

    return Objects.equals(low, other.low) && Objects.equals(high, other.high) && Objects.equals(bus, other.bus);
  }

  @Override
  public int hashCode() {
    return Objects.hash(low, high, bus);
  }
}
