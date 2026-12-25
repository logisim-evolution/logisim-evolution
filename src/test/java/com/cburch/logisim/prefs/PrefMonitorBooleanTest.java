/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.prefs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.prefs.PreferenceChangeEvent;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PrefMonitorBooleanTest {
  private final String preferenceName = "testBoolean" + UUID.randomUUID();

  @AfterEach
  void removeTestPreference() {
    AppPreferences.getPrefs().remove(preferenceName);
  }

  private void assertSetIsImmediate(PrefMonitorBoolean monitor) {
    final var notifications = new AtomicInteger();
    final var notificationThread = new AtomicReference<Thread>();
    monitor.addPropertyChangeListener(
        event -> {
          notifications.incrementAndGet();
          notificationThread.compareAndSet(null, Thread.currentThread());
        });

    monitor.set(true);

    assertTrue(monitor.get());
    assertTrue(monitor.getBoolean());
    assertTrue(AppPreferences.getPrefs().getBoolean(preferenceName, false));
    assertEquals(1, notifications.get());
    assertSame(Thread.currentThread(), notificationThread.get());

    // The preferences report the same change later on their own thread.
    monitor.preferenceChange(
        new PreferenceChangeEvent(AppPreferences.getPrefs(), preferenceName, "true"));
    assertEquals(1, notifications.get());

    monitor.set(true);
    assertEquals(1, notifications.get());
  }

  @Test
  void setImmediatelyUpdatesValueAndNotifiesListenersOnce() {
    assertSetIsImmediate(new PrefMonitorBoolean(preferenceName, false));
  }

  @Test
  void convertMonitorSetImmediatelyUpdatesValueAndNotifiesListenersOnce() {
    assertSetIsImmediate(new PrefMonitorBooleanConvert(preferenceName, false));
  }

  @Test
  void checkBoxUpdatesValueImmediately() {
    final var monitor = new PrefMonitorBoolean(preferenceName, false);
    final var box = monitor.getCheckBox();
    assertFalse(box.isSelected());

    box.doClick();

    assertTrue(monitor.get());
  }

  @Test
  void constructorReadsTheStoredValue() {
    AppPreferences.getPrefs().putBoolean(preferenceName, true);

    final var monitor = new PrefMonitorBoolean(preferenceName, false);

    assertTrue(monitor.get());
  }

  @Test
  void picksUpValuesWrittenToThePreferencesDirectly() throws Exception {
    final var monitor = new PrefMonitorBoolean(preferenceName, false);
    final var notifications = new AtomicInteger();
    monitor.addPropertyChangeListener(event -> notifications.incrementAndGet());

    // The monitor reads the value from the event's node. A node of its own keeps the preferences
    // from also delivering this change to the monitor on their thread while the test runs.
    final var node = Preferences.userRoot().node("logisimTest" + UUID.randomUUID());
    try {
      node.putBoolean(preferenceName, true);
      monitor.preferenceChange(new PreferenceChangeEvent(node, preferenceName, "true"));
    } finally {
      node.removeNode();
    }

    assertTrue(monitor.get());
    assertEquals(1, notifications.get());
  }
}
