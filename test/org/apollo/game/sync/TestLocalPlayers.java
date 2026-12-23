package org.apollo.game.sync;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.apollo.SentEvents;
import org.apollo.game.event.impl.PlayerSynchronizationEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.sync.seg.SegmentType;
import org.apollo.game.sync.seg.SynchronizationSegment;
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

	/**
	 * Tests that a player who walks over the border of their own region (when
	 * their client loads a new map) just walks for everyone else. They were
	 * taken away and put back, and so seen to jump.
	 */
	@Test
	public void testWalkingIntoANewRegion() {
		moveIntoANewRegion(1, SegmentType.WALK);
	}

	/**
	 * Tests the same for a player who runs, whose jump was the longest.
	 */
	@Test
	public void testRunningIntoANewRegion() {
		moveIntoANewRegion(2, SegmentType.RUN);
	}

	/**
	 * Moves the watched player over the border of their region, and checks
	 * what both players are told.
	 * @param steps How many steps they take in the tick.
	 * @param move What the watching player should see.
	 */
	private void moveIntoANewRegion(int steps, SegmentType move) {
		viewer.setPosition(new Position(3250, 3222));
		other.setPosition(new Position(3255, 3222));
		synchronize();
		SentEvents.take(viewer);
		assertFalse(synchronization(other).hasRegionChanged(), "not over it yet");

		other.getWalkingQueue().setRunningQueue(true);
		other.getWalkingQueue().addFirstStep(new Position(3255 + steps, 3222));
		synchronize();
		assertEquals(new Position(3255 + steps, 3222), other.getPosition());
		assertEquals(List.of(move), types(synchronization(viewer)));

		// their own client still has to be told where they are on the new map
		PlayerSynchronizationEvent own = synchronization(other);
		assertTrue(own.hasRegionChanged());
		assertEquals(SegmentType.TELEPORT, own.getSegment().getType());
	}

	/**
	 * Tests that a player who teleports to somewhere still in view is taken
	 * away and put back: a client would show them walking there.
	 */
	@Test
	public void testTeleportingInView() {
		SentEvents.take(viewer);
		other.teleport(new Position(3225, 3224));
		synchronize();
		assertEquals(List.of(SegmentType.REMOVE_CHARACTER, SegmentType.ADD_CHARACTER), types(synchronization(viewer)));
	}

	/**
	 * Gets the synchronization a player was sent in the last tick.
	 * @param player The player.
	 * @return The event.
	 */
	private static PlayerSynchronizationEvent synchronization(Player player) {
		return SentEvents.take(player).stream().filter(PlayerSynchronizationEvent.class::isInstance)
				.map(PlayerSynchronizationEvent.class::cast).reduce((earlier, later) -> later).orElseThrow();
	}

	/**
	 * Gets what a player was told about the others.
	 * @param event The synchronization they were sent.
	 * @return The types of its segments.
	 */
	private static List<SegmentType> types(PlayerSynchronizationEvent event) {
		return event.getSegments().stream().map(SynchronizationSegment::getType).toList();
	}

}
