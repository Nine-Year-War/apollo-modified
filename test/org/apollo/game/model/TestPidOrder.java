package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.apollo.game.action.Action;
import org.apollo.game.scheduling.ScheduledTask;
import org.apollo.game.scheduling.Scheduler;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.Test;

/**
 * Tests PIDs: that every player's PID is their place in the order through
 * logins, logouts and swaps, that swaps come every 100 to 150 ticks, and that
 * players' actions run in PID order, after every other task.
 */
public class TestPidOrder {

	/**
	 * Creates players.
	 * @param count How many.
	 * @return The players.
	 */
	private static List<Player> players(int count) {
		List<Player> players = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			players.add(new Player(new PlayerCredentials("pid" + i, "pw", 0, 0), new Position(3222, 3222)));
		}
		return players;
	}

	/**
	 * Checks that the order holds the players given, each with its place as
	 * its PID.
	 * @param order The order.
	 * @param expected The players it should hold.
	 */
	private static void assertConsistent(PidOrder order, List<Player> expected) {
		assertEquals(expected.size(), order.size());
		Set<Player> seen = new HashSet<>();
		for (int pid = 0; pid < order.size(); pid++) {
			assertEquals(pid, order.get(pid).getPid(), "PID of the player at " + pid);
			seen.add(order.get(pid));
		}
		assertEquals(new HashSet<>(expected), seen);
	}

	/**
	 * Tests adding, removing and swapping.
	 */
	@Test
	public void testOrder() {
		PidOrder order = new PidOrder(new Random(2006));
		List<Player> players = players(200);
		players.forEach(order::add);
		assertConsistent(order, players);

		for (int i = 0; i < 50; i++) {
			Player gone = players.remove(i);
			order.remove(gone);
			assertEquals(-1, gone.getPid());
		}
		assertConsistent(order, players);

		List<Player> before = new ArrayList<>();
		for (int pid = 0; pid < order.size(); pid++) {
			before.add(order.get(pid));
		}
		order.swap();
		assertConsistent(order, players);
		List<Player> after = new ArrayList<>();
		for (int pid = 0; pid < order.size(); pid++) {
			after.add(order.get(pid));
		}
		assertNotEquals(before, after);

		// removing a player who is not in the order changes nothing
		order.remove(players(1).get(0));
		assertConsistent(order, players);
	}

	/**
	 * Tests that swaps happen on their own, 100 to 150 ticks apart.
	 */
	@Test
	public void testSwapTimes() {
		PidOrder order = new PidOrder(new Random(377));
		players(20).forEach(order::add);
		long tick = 0;
		for (int swaps = 0; swaps < 50; swaps++) {
			long next = order.getNextSwap();
			assertTrue(next - tick >= PidOrder.MINIMUM_SWAP_TICKS && next - tick <= PidOrder.MAXIMUM_SWAP_TICKS,
					"swap " + (next - tick) + " ticks after the last");
			Player first = order.get(0);
			order.pulse(next - 1);
			assertSame(first, order.get(0), "no swap before its tick");
			order.pulse(next);
			tick = next;
			assertEquals(next, tick);
			assertNotEquals(next, order.getNextSwap());
		}
	}

	/**
	 * Tests that the scheduler runs other tasks first, in the order they were
	 * scheduled, then players' actions in PID order, and follows a swap.
	 */
	@Test
	public void testActionsRunInPidOrder() {
		PidOrder order = new PidOrder(new Random(317));
		List<Player> players = players(30);
		players.forEach(order::add);

		List<String> ran = new ArrayList<>();
		Scheduler scheduler = new Scheduler();
		for (Player player : players) {
			scheduler.schedule(new Action<Player>(1, true, player) {

				@Override
				public void execute() {
					ran.add("pid " + getCharacter().getPid());
				}

			});
		}
		for (String name : new String[] { "first task", "second task" }) {
			scheduler.schedule(new ScheduledTask(1, true) {

				@Override
				public void execute() {
					ran.add(name);
				}

			});
		}

		scheduler.pulse();
		List<String> expected = new ArrayList<>(List.of("first task", "second task"));
		for (int pid = 0; pid < players.size(); pid++) {
			expected.add("pid " + pid);
		}
		assertEquals(expected, ran);

		order.swap();
		ran.clear();
		scheduler.pulse();
		assertEquals(expected, ran, "after a swap the actions run in the new PID order");
	}

}
