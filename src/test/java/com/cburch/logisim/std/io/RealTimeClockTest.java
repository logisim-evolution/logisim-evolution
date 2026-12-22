/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.std.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.CircuitEvent;
import com.cburch.logisim.circuit.CircuitListener;
import com.cburch.logisim.circuit.CircuitMutation;
import com.cburch.logisim.circuit.CircuitState;
import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.file.Loader;
import com.cburch.logisim.file.LogisimFile;
import com.cburch.logisim.proj.Project;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The clock's update timer must not flood the circuit with events or outlive its state. */
class RealTimeClockTest {

  private Project project;
  private Circuit circuit;
  private CircuitState state;
  private final List<RealTimeClock.TimeState> started = new ArrayList<>();

  @BeforeEach
  void setUp() {
    final var file = LogisimFile.createNew(new Loader(null), null);
    project = new Project(file);
    circuit = file.getMainCircuit();
    circuit.setProject(project);
    project.setCurrentCircuit(circuit);
    state = project.getCircuitState();
    // The timers really run. Keep their nudges from making the simulator thread propagate the
    // state while a test changes it.
    project.getSimulator().setAutoPropagation(false);
  }

  @AfterEach
  void stopTimers() {
    started.forEach(RealTimeClock.TimeState::stop);
  }

  @Test
  void propagationStartsATimerForItsOwnCircuitState() {
    final var clock = addClock(100);

    final var timeState = timeStateAfterPropagation(state, clock);

    assertTrue(timeState.isRunning());
    assertTrue(timeState.belongsTo(state, clock));
  }

  @Test
  void timerTickDoesNotFireCircuitEvents() {
    final var clock = addClock(100);
    final var timeState = timeStateAfterPropagation(state, clock);
    final var events = new ArrayList<CircuitEvent>();
    final CircuitListener listener = events::add;
    circuit.addCircuitListener(listener);
    try {
      for (var i = 0; i < 10; i++) timeState.actionPerformed(null);
    } finally {
      circuit.removeCircuitListener(listener);
    }

    assertEquals(List.of(), events);
    assertTrue(timeState.isRunning());
  }

  @Test
  void timerTickUpdatesTheOutputOnTheNextPropagation() throws InterruptedException {
    final var clock = addClock(100);
    // A root state propagated on this thread, so the project's simulator thread stays out of it.
    final var own = CircuitState.createRootState(project, circuit, Thread.currentThread());
    own.getPropagator().propagate();
    final var timeState = timeStateAfterPropagation(own, clock);
    own.getPropagator().propagate();
    final var before = own.getValue(clock.getLocation()).toLongValue();

    Thread.sleep(5L * RealTimeClock.UPDATE_INTERVAL_MS);
    timeState.actionPerformed(null);
    own.getPropagator().propagate();
    final var after = own.getValue(clock.getLocation()).toLongValue();

    assertTrue(after > before, "expected the clock to advance from " + before + ", got " + after);
  }

  @Test
  void resetStopsTheOldTimerAndTheNextPropagationStartsANewOne() {
    final var clock = addClock(100);
    final var before = timeStateAfterPropagation(state, clock);

    state.reset();
    before.actionPerformed(null);
    final var after = timeStateAfterPropagation(state, clock);

    assertFalse(before.isRunning());
    assertNotSame(before, after);
    assertTrue(after.isRunning());
  }

  @Test
  void removingTheClockStopsItsTimer() {
    final var clock = addClock(100);
    final var timeState = timeStateAfterPropagation(state, clock);

    final var mutation = new CircuitMutation(circuit);
    mutation.remove(clock);
    mutation.execute();
    timeState.actionPerformed(null);

    assertFalse(timeState.isRunning());
  }

  @Test
  void replacedClockGetsATimerForTheReplacement() {
    final var clock = addClock(100);
    final var before = timeStateAfterPropagation(state, clock);

    final var moved =
        RealTimeClock.FACTORY.createComponent(
            Location.create(140, 100, true), clock.getAttributeSet());
    final var mutation = new CircuitMutation(circuit);
    mutation.replace(clock, moved);
    mutation.execute();
    final var after = timeStateAfterPropagation(state, moved);
    before.actionPerformed(null);

    assertFalse(before.isRunning());
    assertTrue(after.isRunning());
    assertTrue(after.belongsTo(state, moved));
  }

  @Test
  void copiedCircuitStateDoesNotShareTheTimer() {
    final var clock = addClock(100);
    final var original = timeStateAfterPropagation(state, clock);

    final var copy = state.cloneAsNewRootState();
    final var copied = assertInstanceOf(RealTimeClock.TimeState.class, copy.getData(clock));
    assertFalse(copied.isRunning());

    final var own = timeStateAfterPropagation(copy, clock);
    assertNotSame(copied, own);
    assertTrue(own.belongsTo(copy, clock));
    assertTrue(original.isRunning());
    assertTrue(original.belongsTo(state, clock));
  }

  @Test
  void timerPausesWhileItsStateIsNotSimulatedAndPropagationResumesIt() {
    final var clock = addClock(100);
    timeStateAfterPropagation(state, clock);
    final var copy = state.cloneAsNewRootState();
    final var timeState = timeStateAfterPropagation(copy, clock);

    timeState.actionPerformed(null);
    assertFalse(timeState.isRunning());

    project.getSimulator().setCircuitState(copy);
    assertSame(timeState, timeStateAfterPropagation(copy, clock));
    assertTrue(timeState.isRunning());
  }

  private Component addClock(int x) {
    final var clock =
        RealTimeClock.FACTORY.createComponent(
            Location.create(x, 100, true), RealTimeClock.FACTORY.createAttributeSet());
    final var mutation = new CircuitMutation(circuit);
    mutation.add(clock);
    mutation.execute();
    return clock;
  }

  private RealTimeClock.TimeState timeStateAfterPropagation(
      CircuitState circuitState, Component clock) {
    clock.propagate(circuitState);
    final var timeState =
        assertInstanceOf(RealTimeClock.TimeState.class, circuitState.getData(clock));
    started.add(timeState);
    return timeState;
  }
}
