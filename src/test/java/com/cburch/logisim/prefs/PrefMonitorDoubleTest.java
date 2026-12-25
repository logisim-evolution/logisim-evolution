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
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.prefs.PreferenceChangeEvent;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PrefMonitorDoubleTest {
  private final String preferenceName = "testDouble" + UUID.randomUUID();

  @AfterEach
  void removeTestPreference() {
    AppPreferences.getPrefs().remove(preferenceName);
  }

  @Test
  void setImmediatelyUpdatesValueAndNotifiesListenersOnce() {
    final var monitor = new PrefMonitorDouble(preferenceName, 1.0);
    final var notifications = new AtomicInteger();
    final var notificationThread = new AtomicReference<Thread>();
    monitor.addPropertyChangeListener(
        event -> {
          notifications.incrementAndGet();
          notificationThread.compareAndSet(null, Thread.currentThread());
        });

    monitor.set(1.5);

    assertEquals(1.5, monitor.get());
    assertEquals(1.5, AppPreferences.getPrefs().getDouble(preferenceName, Double.NaN));
    assertEquals(1, notifications.get());
    assertSame(Thread.currentThread(), notificationThread.get());

    // The preferences report the same change later on their own thread.
    monitor.preferenceChange(
        new PreferenceChangeEvent(AppPreferences.getPrefs(), preferenceName, "1.5"));
    assertEquals(1, notifications.get());
  }

  @Test
  void settingTheCurrentValueDoesNotNotify() {
    final var monitor = new PrefMonitorDouble(preferenceName, 1.0);
    final var notifications = new AtomicInteger();
    monitor.addPropertyChangeListener(event -> notifications.incrementAndGet());

    monitor.set(1.0);

    assertEquals(1.0, monitor.get());
    assertEquals(0, notifications.get());
  }

  @Test
  void constructorReadsTheStoredValue() {
    AppPreferences.getPrefs().putDouble(preferenceName, 3.25);

    final var monitor = new PrefMonitorDouble(preferenceName, 1.0);

    assertEquals(3.25, monitor.get());
  }

  @Test
  void picksUpValuesWrittenToThePreferencesDirectly() throws Exception {
    final var monitor = new PrefMonitorDouble(preferenceName, 1.0);
    final var notifications = new AtomicInteger();
    monitor.addPropertyChangeListener(event -> notifications.incrementAndGet());

    // The monitor reads the value from the event's node. A node of its own keeps the preferences
    // from also delivering this change to the monitor on their thread while the test runs.
    final var node = Preferences.userRoot().node("logisimTest" + UUID.randomUUID());
    try {
      node.putDouble(preferenceName, 2.0);
      monitor.preferenceChange(new PreferenceChangeEvent(node, preferenceName, "2.0"));
    } finally {
      node.removeNode();
    }

    assertEquals(2.0, monitor.get());
    assertEquals(1, notifications.get());
  }
}
