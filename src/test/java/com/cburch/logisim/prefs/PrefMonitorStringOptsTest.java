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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.prefs.AbstractPreferences;
import java.util.prefs.PreferenceChangeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PrefMonitorStringOptsTest {

  private String preferenceName;

  @AfterEach
  void removeTestPreference() {
    if (preferenceName != null) {
      AppPreferences.getPrefs().remove(preferenceName);
    }
  }

  @Test
  void setUpdatesInMemoryValueSynchronously() {
    preferenceName = "testStringOption-" + System.nanoTime();
    final var monitor = new PrefMonitorStringOpts(preferenceName, new String[] {"first", "second"}, "first");

    monitor.set("second");

    assertEquals("second", monitor.get());
  }

  @Test
  void setFiresPropertyChangeSynchronously() {
    preferenceName = "testStringOption-" + System.nanoTime();
    final var monitor =
        new PrefMonitorStringOpts(
            preferenceName, new String[] {"first", "second"}, "first");
    final var events = new ArrayList<PropertyChangeEvent>();
    final PropertyChangeListener listener = events::add;
    monitor.addPropertyChangeListener(listener);

    monitor.set("second");

    assertEquals("second", monitor.get());
    assertEquals(1, events.size());
    final var event = events.get(0);
    assertEquals(preferenceName, event.getPropertyName());
    assertEquals("first", event.getOldValue());
    assertEquals("second", event.getNewValue());
  }

  @Test
  void setDoesNotNotifyWhenNormalizedValueIsUnchanged() {
    preferenceName = "testStringOption-" + System.nanoTime();
    final var monitor =
        new PrefMonitorStringOpts(
            preferenceName, new String[] {"first", "second"}, "first");
    final var events = new ArrayList<PropertyChangeEvent>();
    final PropertyChangeListener listener = events::add;
    monitor.addPropertyChangeListener(listener);

    monitor.set("invalid");

    assertEquals("first", monitor.get());
    assertTrue(events.isEmpty());
  }

  @Test
  void setIsNotUndoneByConcurrentStalePreferenceChange() throws Exception {
    preferenceName = "testStringOption-" + System.nanoTime();
    final var monitor =
        new PrefMonitorStringOpts(
            preferenceName, new String[] {"first", "second", "third"}, "first");
    // Isolate the monitor from the shared node so only the controlled event below reaches it.
    AppPreferences.getPrefs().removePreferenceChangeListener(monitor);

    final var getEntered = new CountDownLatch(1);
    final var releaseGet = new CountDownLatch(1);
    final var staleNode = new StubPreferences(getEntered, releaseGet, "second");

    final var changeThread =
        new Thread(
            () ->
                monitor.preferenceChange(
                    new PreferenceChangeEvent(staleNode, preferenceName, "second")));
    changeThread.start();
    assertTrue(getEntered.await(5, TimeUnit.SECONDS), "preferenceChange should read the node");

    final var setThread = new Thread(() -> monitor.set("third"));
    setThread.start();
    // In the fixed code set() blocks on the lock held by the in-flight preferenceChange();
    // previously it completed immediately and its value was then overwritten.
    final var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < deadline
        && setThread.isAlive()
        && setThread.getState() != Thread.State.BLOCKED) {
      Thread.sleep(5);
    }

    releaseGet.countDown();
    changeThread.join(5000);
    setThread.join(5000);

    assertFalse(changeThread.isAlive(), "preferenceChange thread should finish");
    assertFalse(setThread.isAlive(), "set thread should finish");
    assertEquals("third", monitor.get());
  }

  @Test
  void preferenceChangeAppliesStoredValueAndNotifiesOnce() {
    preferenceName = "testStringOption-" + System.nanoTime();
    final var monitor =
        new PrefMonitorStringOpts(
            preferenceName, new String[] {"first", "second"}, "first");
    AppPreferences.getPrefs().removePreferenceChangeListener(monitor);
    final var events = new ArrayList<PropertyChangeEvent>();
    final PropertyChangeListener listener = events::add;
    monitor.addPropertyChangeListener(listener);

    final var node =
        new StubPreferences(new CountDownLatch(0), new CountDownLatch(0), "second");
    monitor.preferenceChange(new PreferenceChangeEvent(node, preferenceName, "second"));

    assertEquals("second", monitor.get());
    assertEquals(1, events.size());
    assertEquals(preferenceName, events.get(0).getPropertyName());
    assertEquals("first", events.get(0).getOldValue());
    assertEquals("second", events.get(0).getNewValue());
  }

  @Test
  void preferenceChangeFallsBackToDefaultForUnknownStoredValue() {
    preferenceName = "testStringOption-" + System.nanoTime();
    final var monitor =
        new PrefMonitorStringOpts(
            preferenceName, new String[] {"first", "second"}, "first");
    AppPreferences.getPrefs().removePreferenceChangeListener(monitor);
    monitor.set("second");
    final var events = new ArrayList<PropertyChangeEvent>();
    final PropertyChangeListener listener = events::add;
    monitor.addPropertyChangeListener(listener);

    final var node =
        new StubPreferences(new CountDownLatch(0), new CountDownLatch(0), "unknown");
    monitor.preferenceChange(new PreferenceChangeEvent(node, preferenceName, "unknown"));

    assertEquals("first", monitor.get());
    assertEquals(1, events.size());
    assertEquals("second", events.get(0).getOldValue());
    assertEquals("first", events.get(0).getNewValue());
  }

  private static final class StubPreferences extends AbstractPreferences {
    private final CountDownLatch getEntered;
    private final CountDownLatch releaseGet;
    private final String storedValue;

    StubPreferences(CountDownLatch getEntered, CountDownLatch releaseGet, String storedValue) {
      super(null, "");
      this.getEntered = getEntered;
      this.releaseGet = releaseGet;
      this.storedValue = storedValue;
    }

    @Override
    protected void putSpi(String key, String value) {}

    @Override
    protected String getSpi(String key) {
      getEntered.countDown();
      try {
        if (!releaseGet.await(5, TimeUnit.SECONDS)) {
          throw new IllegalStateException("timed out waiting to be released");
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(e);
      }
      return storedValue;
    }

    @Override
    protected void removeSpi(String key) {}

    @Override
    protected void removeNodeSpi() {}

    @Override
    protected String[] keysSpi() {
      return new String[0];
    }

    @Override
    protected String[] childrenNamesSpi() {
      return new String[0];
    }

    @Override
    protected AbstractPreferences childSpi(String name) {
      return null;
    }

    @Override
    protected void syncSpi() {}

    @Override
    protected void flushSpi() {}
  }
}
