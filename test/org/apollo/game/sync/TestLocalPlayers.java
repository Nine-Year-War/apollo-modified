package org.apollo.game.sync;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests which players a player's client is told about, through the game's
 * own synchronization: those near them on their plane, until they are not.
 */
public class TestLocalPlayers {

	/**
	 * Where the watching player stands.
	 */
	private static final Position HERE = new Position(3222, 3222);

	/**
	 * The player watching and the player watched.
	 */
	private Player viewer, other;

	/**
	 * Puts both players in the world, side by side.
	 */
	@BeforeEach
	public void setUp() {
		viewer = new Player(new PlayerCredentials("viewer", "pw", 0, 0), HERE);
		other = new Player(new PlayerCredentials("other", "pw", 0, 0), new Position(3223, 3222));
		assertTrue(World.getWorld().getPlayerRepository().add(viewer));
		assertTrue(World.getWorld().getPlayerRepository().add(other));
		for (int i = 0; i < 20; i++) {
			synchronize(); // the viewing distance grows by one a tick
		}
		assertTrue(viewer.getLocalPlayerList().contains(other));
	}

	/**
	 * Takes the players out of the world.
	 */
	@AfterEach
	public void tearDown() {
		World.getWorld().getPlayerRepository().remove(viewer);
		World.getWorld().getPlayerRepository().remove(other);
	}

	/**
	 * Runs a tick's synchronization.
	 */
	private static void synchronize() {
		new SequentialClientSynchronizer().synchronize();
	}

	/**
	 * Tests that a player who walks away goes out of view whichever way they
	 * went. Those who went west or south once stayed in view for ever.
	 */
	@Test
	public void testOutOfViewEveryWay() {
		int[][] ways = { { 30, 0 }, { -30, 0 }, { 0, 30 }, { 0, -30 }, { -30, -30 } };
		for (int[] way : ways) {
			other.setPosition(new Position(3222 + way[0], 3222 + way[1]));
			synchronize();
			assertFalse(viewer.getLocalPlayerList().contains(other), "went " + way[0] + ", " + way[1]);
			other.setPosition(new Position(3223, 3222));
			synchronize();
			assertTrue(viewer.getLocalPlayerList().contains(other), "back in view");
		}
	}

	/**
	 * Tests that players only see those on their own plane: the client draws
	 * everyone it is told about on its player's plane.
	 */
	@Test
	public void testOtherPlanesOutOfView() {
		other.setPosition(new Position(3223, 3222, 1));
		synchronize();
		assertFalse(viewer.getLocalPlayerList().contains(other), "upstairs");
		viewer.setPosition(new Position(3222, 3222, 1));
		synchronize();
		assertTrue(viewer.getLocalPlayerList().contains(other), "both upstairs");
	}

	/**
	 * Tests that a player who leaves the world goes out of view.
	 */
	@Test
	public void testLeavingTheWorld() {
		World.getWorld().getPlayerRepository().remove(other);
		synchronize();
		assertFalse(viewer.getLocalPlayerList().contains(other));
	}

}
