package org.apollo.game.scheduling;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests that a task with a delay of n runs every n pulses: combat, death,
 * recovery and skills all count on it.
 */
public class TestScheduledTask {

	/**
	 * Runs a task for a number of pulses.
	 * @param delay The task's delay.
	 * @param immediate Whether it runs on the first pulse.
	 * @param pulses How many pulses to run.
	 * @return The pulses (counted from 0) on which it ran.
	 */
	private static List<Integer> runs(int delay, boolean immediate, int pulses) {
		List<Integer> runs = new ArrayList<>();
		int[] pulse = { 0 };
		Scheduler scheduler = new Scheduler();
		scheduler.schedule(new ScheduledTask(delay, immediate) {

			@Override
			public void execute() {
				runs.add(pulse[0]);
			}

		});
		for (; pulse[0] < pulses; pulse[0]++) {
			scheduler.pulse();
		}
		return runs;
	}

	/**
	 * Tests the delays the game uses.
	 */
	@Test
	public void testDelays() {
		assertEquals(List.of(0, 1, 2, 3, 4), runs(1, true, 5), "every tick, from the first");
		assertEquals(List.of(1, 2, 3, 4), runs(1, false, 5), "every tick, from the next");
		assertEquals(List.of(0, 1, 2, 3, 4), runs(0, true, 5), "a delay of 0 is every tick");
		assertEquals(List.of(0, 4, 8), runs(4, true, 12), "every 4 ticks, from the first");
		assertEquals(List.of(50, 100), runs(50, false, 101), "every 50 ticks");
	}

	/**
	 * Tests changing the delay from inside the task, as a distanced action
	 * does once it reaches its target.
	 */
	@Test
	public void testChangingDelay() {
		List<Integer> runs = new ArrayList<>();
		int[] pulse = { 0 };
		Scheduler scheduler = new Scheduler();
		scheduler.schedule(new ScheduledTask(0, true) {

			@Override
			public void execute() {
				runs.add(pulse[0]);
				if (pulse[0] == 2) {
					setDelay(3);
				}
			}

		});
		for (; pulse[0] < 10; pulse[0]++) {
			scheduler.pulse();
		}
		assertEquals(List.of(0, 1, 2, 5, 8), runs);
	}

}
