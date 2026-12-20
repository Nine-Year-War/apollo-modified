package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.game.model.region.CollisionMap;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests that the walking queue checks every step against the world's
 * collision map: a path through a wall stops at the wall.
 */
public class TestWalkingCollision {

	/**
	 * The player.
	 */
	private Player player;

	/**
	 * Loads an open map square around Lumbridge into the world, with a wall
	 * between x 3224 and 3225 at y 3222, and puts a player at (3222, 3222).
	 */
	@BeforeEach
	public void setUp() {
		World.getWorld().getRegionRepository().createSquare(50, 50);
		CollisionMap collision = World.getWorld().getCollisionMap();
		collision.addWall(3225, 3222, 0, 0, 0, false);
		player = new Player(new PlayerCredentials("walker", "pw", 0, 0), new Position(3222, 3222));
	}

	/**
	 * Takes the map out of the world again.
	 */
	@AfterEach
	public void tearDown() {
		World.getWorld().getRegionRepository().clear();
	}

	/**
	 * Tests that a path through the wall ends before it, and that later steps
	 * of the same path are ignored, but a new path is not.
	 */
	@Test
	public void testPathStopsAtWall() {
		WalkingQueue queue = player.getWalkingQueue();
		assertTrue(queue.addFirstStep(new Position(3223, 3222)));
		queue.addStep(new Position(3227, 3222));
		assertEquals(2, queue.size(), "3223 and 3224, not past the wall");
		queue.addStep(new Position(3224, 3225));
		assertEquals(2, queue.size(), "the rest of a blocked path is ignored");
		for (int i = 0; i < 5; i++) {
			queue.pulse();
		}
		assertEquals(new Position(3224, 3222), player.getPosition());

		assertTrue(queue.addFirstStep(new Position(3224, 3223)));
		queue.addStep(new Position(3226, 3223));
		assertEquals(3, queue.size(), "a new path around the wall");
	}

}
