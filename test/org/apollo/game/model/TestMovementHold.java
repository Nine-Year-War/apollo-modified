package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests holding a character still ({@link Character#holdMovement(long, long)}),
 * as freezing spells and stuns do: the walking queue does not move it, drops
 * what it holds, and says it stays where it is.
 */
public class TestMovementHold {

	/**
	 * The player.
	 */
	private Player player;

	/**
	 * Loads an open map square and puts a player at (3222, 3222).
	 */
	@BeforeEach
	public void setUp() {
		World.getWorld().getRegionRepository().createSquare(50, 50);
		player = new Player(new PlayerCredentials("holder", "pw", 0, 0), new Position(3222, 3222));
	}

	/**
	 * Takes the map out of the world again.
	 */
	@AfterEach
	public void tearDown() {
		World.getWorld().getRegionRepository().clear();
	}

	/**
	 * Gets the current tick.
	 * @return The tick.
	 */
	private static long now() {
		return World.getWorld().getTick();
	}

	/**
	 * Runs a tick and the player's movement.
	 */
	private void tick() {
		World.getWorld().pulse();
		player.getWalkingQueue().pulse();
	}

	/**
	 * Queues steps east.
	 * @param steps How many.
	 */
	private void walkEast(int steps) {
		WalkingQueue queue = player.getWalkingQueue();
		Position at = player.getPosition();
		for (int i = 1; i <= steps; i++) {
			queue.addStep(new Position(at.getX() + i, at.getY()));
		}
	}

	/**
	 * Tests a hold from the current tick: no step this tick or while it lasts,
	 * the path dropped rather than walked afterwards, and moving again once
	 * it ends.
	 */
	@Test
	public void testHeldStill() {
		World.getWorld().pulse();
		long tick = now();
		player.holdMovement(tick, tick + 3);
		walkEast(5);
		assertTrue(player.isMovementHeld());
		assertEquals(new Position(3222, 3222), player.getWalkingQueue().getNextPosition(), "stays where it is");
		player.getWalkingQueue().pulse();
		assertEquals(new Position(3222, 3222), player.getPosition());
		assertEquals(0, player.getWalkingQueue().size(), "the path is dropped");

		tick(); // tick + 1
		walkEast(1);
		tick(); // tick + 2
		assertEquals(new Position(3222, 3222), player.getPosition(), "still held");
		tick(); // tick + 3: free again, but nothing queued
		assertFalse(player.isMovementHeld());
		assertEquals(new Position(3222, 3222), player.getPosition());
		walkEast(1);
		player.getWalkingQueue().pulse();
		assertEquals(new Position(3223, 3222), player.getPosition());
	}

	/**
	 * Tests a hold from the next tick: this tick's step still happens (a
	 * stun after a push), the next one's does not.
	 */
	@Test
	public void testHoldFromNextTick() {
		World.getWorld().pulse();
		long tick = now();
		player.holdMovement(tick + 1, tick + 3);
		walkEast(2);
		assertFalse(player.isMovementHeld());
		player.getWalkingQueue().pulse();
		assertEquals(new Position(3223, 3222), player.getPosition(), "this tick's step");
		tick();
		assertEquals(new Position(3223, 3222), player.getPosition(), "held from the next");
	}

	/**
	 * Tests that a hold overlapping one in force lengthens it, and that
	 * releasing ends it at once.
	 */
	@Test
	public void testOverlapAndRelease() {
		World.getWorld().pulse();
		long tick = now();
		player.holdMovement(tick + 1, tick + 3);
		player.holdMovement(tick, tick + 8);
		assertTrue(player.isMovementHeld(), "the longer hold starts now");
		for (int i = 0; i < 6; i++) {
			tick();
		}
		assertTrue(player.isMovementHeld(), "and lasts to its end");
		player.releaseMovement();
		assertFalse(player.isMovementHeld());
		walkEast(1);
		player.getWalkingQueue().pulse();
		assertEquals(new Position(3223, 3222), player.getPosition());
	}

	/**
	 * Tests being busy: until the tick given, not on it, and ended early.
	 */
	@Test
	public void testBusy() {
		assertFalse(player.isBusy());
		player.setBusyUntil(now() + 2);
		assertTrue(player.isBusy());
		tick();
		assertTrue(player.isBusy());
		tick();
		assertFalse(player.isBusy());
		player.setBusyUntil(now() + 2);
		player.setBusyUntil(0);
		assertFalse(player.isBusy());
	}

}
