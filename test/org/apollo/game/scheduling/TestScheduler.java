package org.apollo.game.scheduling;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * A test for the {@link Scheduler} class.
 */
public final class TestScheduler {

	/**
	 * A task that notes its name when it runs.
	 */
	private static final class Note extends ScheduledTask {

		private final String name;
		private final int order;
		private final List<String> notes;

		private Note(String name, int order, List<String> notes) {
			super(1, true);
			this.name = name;
			this.order = order;
			this.notes = notes;
		}

		@Override
		public int getOrder() {
			return order;
		}

		@Override
		public void execute() {
			notes.add(name);
		}

	}

	/**
	 * Tests that tasks run by their order, then in the order they were
	 * scheduled in.
	 */
	@Test
	public void testOrder() {
		Scheduler scheduler = new Scheduler();
		List<String> notes = new ArrayList<>();
		scheduler.schedule(new Note("second player", 2, notes));
		scheduler.schedule(new Note("a", 0, notes));
		scheduler.schedule(new Note("first player", 1, notes));
		scheduler.schedule(new Note("b", 0, notes));
		scheduler.schedule(new Note("hits", -1, notes));
		scheduler.pulse();
		assertEquals(List.of("hits", "a", "b", "first player", "second player"), notes);
	}

	/**
	 * Tests that a task that fails, however badly, is stopped and does not
	 * keep the others from running.
	 */
	@Test
	public void testFailingTasks() {
		Scheduler scheduler = new Scheduler();
		List<String> notes = new ArrayList<>();
		int[] attempts = new int[1];
		for (Throwable failure : new Throwable[] { new IllegalStateException("for this test"), new StackOverflowError("for this test") }) {
			scheduler.schedule(new ScheduledTask(1, true) {

				@Override
				public void execute() {
					attempts[0]++;
					switch (failure) {
					case RuntimeException e -> throw e;
					case Error e -> throw e;
					default -> throw new AssertionError();
					}
				}

			});
		}
		scheduler.schedule(new Note("after", 0, notes));
		scheduler.pulse();
		scheduler.pulse();
		assertEquals(List.of("after", "after"), notes);
		assertEquals(2, attempts[0], "each failing task runs once");
	}

	/**
	 * Tests tasks that fail outside of running: one that cannot be stopped
	 * either, and one that cannot say where it runs. Both are dropped, and
	 * the others keep their order.
	 */
	@Test
	public void testTasksFailingOtherwise() {
		Scheduler scheduler = new Scheduler();
		List<String> notes = new ArrayList<>();
		int[] attempts = new int[2];
		scheduler.schedule(new ScheduledTask(1, true) {

			@Override
			public void execute() {
				attempts[0]++;
				throw new IllegalStateException("for this test");
			}

			@Override
			public void stop() {
				throw new NoSuchMethodError("for this test");
			}

		});
		scheduler.schedule(new Note("second", 2, notes));
		scheduler.schedule(new ScheduledTask(1, true) {

			@Override
			public void execute() {
				attempts[1]++;
			}

			@Override
			public int getOrder() {
				throw new NoSuchMethodError("for this test");
			}

		});
		scheduler.schedule(new Note("first", 1, notes));
		scheduler.pulse();
		scheduler.pulse();
		assertEquals(List.of("first", "second", "first", "second"), notes);
		assertEquals(1, attempts[0], "it failed, and could not be stopped");
		assertEquals(0, attempts[1], "it has no place to run in");
	}

}
