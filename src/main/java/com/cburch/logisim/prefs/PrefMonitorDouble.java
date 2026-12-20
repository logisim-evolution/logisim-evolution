/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.prefs;

import java.util.prefs.PreferenceChangeEvent;

/**
 * Represents a preference monitor for double values. This class listens
 * to preference changes and appropriately updates its internal value.
 */
class PrefMonitorDouble extends AbstractPrefMonitor<Double> {
  /** Default double value for this preference monitor. */
  private final double dflt;

  /** Current double value of this preference monitor. */
  private double value;

  /**
   * Constructs a new preference monitor for double values.
   *
   * @param name The name of the preference.
   * @param dflt The default double value.
   */
  public PrefMonitorDouble(String name, double dflt) {
    super(name);
    this.dflt = dflt;
    this.value = dflt;
    final var prefs = AppPreferences.getPrefs();
    value = prefs.getDouble(name, dflt);
    prefs.addPreferenceChangeListener(this);
  }

  /**
   * Retrieves the current value of the preference.
   *
   * @return The current double value.
   */
  public Double get() {
    return value;
  }

  /**
   * Handles preference changes and updates the internal value if needed.
   * Does nothing if newValue is the same as the current value.
   *
   * @param event The event indicating a preference change.
   */
  public void preferenceChange(PreferenceChangeEvent event) {
    final var prefs = event.getNode();
    final var prop = event.getKey();
    final var name = getIdentifier();
    if (prop.equals(name)) {
      final double oldValue;
      final double newValue;
      // Must not run between the two steps of set(), or it would bring back the old value.
      synchronized (this) {
        oldValue = value;
        newValue = prefs.getDouble(name, dflt);
        value = newValue;
      }
      if (newValue != oldValue) {
        AppPreferences.firePropertyChange(name, oldValue, newValue);
      }
    }
  }

  /**
   * Sets the preference value.
   * Does nothing if newValue is the same as the current value.
   *
   * @param newValue The new double value to set.
   */
  public void set(Double newValue) {
    final double newVal = newValue;
    final double oldValue;
    synchronized (this) {
      oldValue = value;
      if (newVal != oldValue) {
        value = newVal;
        AppPreferences.getPrefs().putDouble(getIdentifier(), newVal);
      }
    }
    // Listeners run outside the lock, since they may show a dialog or change preferences.
    if (newVal != oldValue) {
      AppPreferences.firePropertyChange(getIdentifier(), oldValue, newVal);
    }
  }
}
