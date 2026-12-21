package org.apollo.game.model.region;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the line of sight: what blocks a projectile and what does not, and
 * the exact tiles the line passes through.
 */
public class TestLineOfSight {

	/**
	 * A tile in the middle of the map square the tests use.
	 */
	private static final int X = 3232, Y = 3232;

	/**
	 * The collision map.
	 */
	private CollisionMap collision;

	/**
	 * Creates a map with one empty map square, around (3232, 3232).
	 */
	@BeforeEach
	public void createMap() {
		RegionRepository regions = new RegionRepository();
		regions.createSquare(X / 64, Y / 64);
		collision = new CollisionMap(regions);
	}

	/**
	 * Gets whether there is a line of sight from (X, Y) to an offset from it.
	 * @param dx The x offset.
	 * @param dy The y offset.
	 * @return {@code true} if there is.
	 */
	private boolean sees(int dx, int dy) {
		return collision.hasLineOfSight(X, Y, 0, X + dx, Y + dy);
	}

	/**
	 * Tests that open ground blocks nothing, in any direction.
	 */
	@Test
	public void testOpen() {
		for (int dx = -10; dx <= 10; dx++) {
			for (int dy = -10; dy <= 10; dy++) {
				assertTrue(sees(dx, dy), dx + "," + dy);
			}
		}
	}

	/**
	 * Tests that an object blocks only if it blocks projectiles: a solid
	 * object that does not (such as a fence post) can be shot past.
	 */
	@Test
	public void testObjects() {
		collision.addObject(X + 3, Y, 0, 1, 1, 0, false);
		assertTrue(sees(6, 0), "shot over an object that only blocks walking");
		collision.removeObject(X + 3, Y, 0, 1, 1, 0, false);

		collision.addObject(X + 3, Y, 0, 1, 1, 0, true);
		assertFalse(sees(6, 0));
		assertFalse(collision.hasLineOfSight(X + 6, Y, 0, X, Y), "blocked both ways");
		assertTrue(sees(6, 2), "a line that misses it");
	}

	/**
	 * Tests that a projectile-blocking wall blocks from either side, and a
	 * wall that only blocks walking (a fence) does not.
	 */
	@Test
	public void testWalls() {
		collision.addWall(X + 3, Y, 0, 0, 0, false); // the west side of (X + 3, Y)
		assertTrue(sees(6, 0), "shot over a fence");
		collision.removeWall(X + 3, Y, 0, 0, 0, false);

		collision.addWall(X + 3, Y, 0, 0, 0, true);
		assertFalse(sees(6, 0), "from the west");
		assertFalse(collision.hasLineOfSight(X + 6, Y, 0, X, Y), "from the east");
		assertTrue(sees(2, 0), "short of the wall");
		assertTrue(collision.hasLineOfSight(X + 3, Y, 0, X + 6, Y), "from beyond it");
	}

	/**
	 * Tests that the target's own tile does not block (the target stands on
	 * it), but its walls do.
	 */
	@Test
	public void testTargetTile() {
		collision.addObject(X + 4, Y, 0, 1, 1, 0, true);
		assertTrue(sees(4, 0));
		assertFalse(sees(5, 0), "beyond it");

		collision.addWall(X + 4, Y + 4, 0, 0, 0, true); // the west side of (X + 4, Y + 4)
		assertFalse(collision.hasLineOfSight(X, Y + 4, 0, X + 4, Y + 4), "through the target's wall");
		assertTrue(collision.hasLineOfSight(X + 8, Y + 4, 0, X + 4, Y + 4), "from its open side");
	}

	/**
	 * Tests the tiles a shallow line passes through: from (X, Y) to (X + 4,
	 * Y + 1) it crosses into the next row at x + 2, so (X + 2, Y + 1) is on it
	 * and (X + 2, Y + 2) is not.
	 */
	@Test
	public void testLineTiles() {
		collision.addObject(X + 2, Y + 2, 0, 1, 1, 0, true);
		assertTrue(sees(4, 1));
		collision.removeObject(X + 2, Y + 2, 0, 1, 1, 0, true);

		collision.addObject(X + 2, Y + 1, 0, 1, 1, 0, true);
		assertFalse(sees(4, 1));
	}

	/**
	 * Tests a diagonal through a blocked tile, and one beside it.
	 */
	@Test
	public void testDiagonal() {
		collision.addObject(X + 2, Y + 2, 0, 1, 1, 0, true);
		assertFalse(sees(4, 4));
		assertFalse(sees(4, 3), "crosses into it at x + 2");
		assertTrue(sees(2, 4), "passes beside it, through (X + 1, Y + 2) and (X + 2, Y + 3)");
		assertTrue(sees(-4, -4), "the other way");
	}

}
