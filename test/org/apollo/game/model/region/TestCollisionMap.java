package org.apollo.game.model.region;

import static org.apollo.game.model.region.CollisionFlag.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.TreeMap;

import org.apollo.game.model.Direction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the collision map against the client's rules: the flags each wall
 * type and rotation sets (the client's {@code CollisionMap.addWall}), the
 * pathfinder's masks, objects, blocked floors, steps in every direction, and
 * the tests for reaching objects and walls.
 */
public class TestCollisionMap {

	/**
	 * A tile in the middle of the map square the tests use.
	 */
	private static final int X = 3232, Y = 3232;

	/**
	 * The regions.
	 */
	private RegionRepository regions;

	/**
	 * The collision map.
	 */
	private CollisionMap collision;

	/**
	 * Creates a map with one empty map square, around (3232, 3232).
	 */
	@BeforeEach
	public void createMap() {
		regions = new RegionRepository();
		regions.createSquare(X / 64, Y / 64);
		collision = new CollisionMap(regions);
	}

	/**
	 * Gets the non-zero flags around (X, Y), keyed by offset.
	 * @return The flags, by "dx,dy".
	 */
	private Map<String, Integer> flagsAround() {
		Map<String, Integer> flags = new TreeMap<>();
		for (int dx = -2; dx <= 2; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				int value = collision.getFlags(X + dx, Y + dy, 0);
				if (value != 0) {
					flags.put(dx + "," + dy, value);
				}
			}
		}
		return flags;
	}

	/**
	 * Adds a wall at (X, Y), checks the flags it sets and that removing it
	 * clears them.
	 * @param type The wall's type.
	 * @param rotation The wall's rotation.
	 * @param expected The flags expected, as "dx,dy" and flag pairs.
	 */
	private void assertWall(int type, int rotation, Object... expected) {
		Map<String, Integer> walk = new TreeMap<>();
		Map<String, Integer> both = new TreeMap<>();
		for (int i = 0; i < expected.length; i += 2) {
			int flag = (Integer) expected[i + 1];
			walk.merge((String) expected[i], flag, (a, b) -> a | b);
			both.merge((String) expected[i], flag | flag << 9, (a, b) -> a | b);
		}
		collision.addWall(X, Y, 0, type, rotation, false);
		assertEquals(walk, flagsAround(), "type " + type + ", rotation " + rotation);
		collision.removeWall(X, Y, 0, type, rotation, false);
		assertEquals(Map.of(), flagsAround());

		collision.addWall(X, Y, 0, type, rotation, true);
		assertEquals(both, flagsAround(), "type " + type + ", rotation " + rotation + ", impenetrable");
		collision.removeWall(X, Y, 0, type, rotation, true);
		assertEquals(Map.of(), flagsAround());
	}

	/**
	 * Tests the pathfinder's masks against the client's literals.
	 */
	@Test
	public void testMasks() {
		assertEquals(0x1280108, MASK_WEST);
		assertEquals(0x1280180, MASK_EAST);
		assertEquals(0x1280102, MASK_SOUTH);
		assertEquals(0x1280120, MASK_NORTH);
		assertEquals(0x128010e, MASK_SOUTH_WEST);
		assertEquals(0x1280183, MASK_SOUTH_EAST);
		assertEquals(0x1280138, MASK_NORTH_WEST);
		assertEquals(0x12801e0, MASK_NORTH_EAST);
		assertEquals(WALL_WEST << 9, PROJECTILE_WEST);
		assertEquals(OCCUPIED << 9, PROJECTILE_OCCUPIED);
	}

	/**
	 * Tests every wall type and rotation against the client's.
	 */
	@Test
	public void testWalls() {
		assertWall(0, 0, "0,0", WALL_WEST, "-1,0", WALL_EAST);
		assertWall(0, 1, "0,0", WALL_NORTH, "0,1", WALL_SOUTH);
		assertWall(0, 2, "0,0", WALL_EAST, "1,0", WALL_WEST);
		assertWall(0, 3, "0,0", WALL_SOUTH, "0,-1", WALL_NORTH);
		for (int type : new int[] { 1, 3 }) {
			assertWall(type, 0, "0,0", WALL_NORTH_WEST, "-1,1", WALL_SOUTH_EAST);
			assertWall(type, 1, "0,0", WALL_NORTH_EAST, "1,1", WALL_SOUTH_WEST);
			assertWall(type, 2, "0,0", WALL_SOUTH_EAST, "1,-1", WALL_NORTH_WEST);
			assertWall(type, 3, "0,0", WALL_SOUTH_WEST, "-1,-1", WALL_NORTH_EAST);
		}
		assertWall(2, 0, "0,0", WALL_WEST | WALL_NORTH, "-1,0", WALL_EAST, "0,1", WALL_SOUTH);
		assertWall(2, 1, "0,0", WALL_EAST | WALL_NORTH, "0,1", WALL_SOUTH, "1,0", WALL_WEST);
		assertWall(2, 2, "0,0", WALL_EAST | WALL_SOUTH, "1,0", WALL_WEST, "0,-1", WALL_NORTH);
		assertWall(2, 3, "0,0", WALL_WEST | WALL_SOUTH, "0,-1", WALL_NORTH, "-1,0", WALL_EAST);
	}

	/**
	 * Tests objects: every tile covered, width and length swapped by
	 * rotations 1 and 3, and the projectile flag only when impenetrable.
	 */
	@Test
	public void testObjects() {
		collision.addObject(X, Y, 0, 2, 1, 0, true);
		assertEquals(Map.of("0,0", OCCUPIED | PROJECTILE_OCCUPIED, "1,0", OCCUPIED | PROJECTILE_OCCUPIED), flagsAround());
		collision.removeObject(X, Y, 0, 2, 1, 0, true);
		collision.addObject(X, Y, 0, 2, 1, 1, false);
		assertEquals(Map.of("0,0", OCCUPIED, "0,1", OCCUPIED), flagsAround());
		collision.removeObject(X, Y, 0, 2, 1, 1, false);
		collision.addObject(X, Y, 0, 2, 1, 3, false);
		assertEquals(Map.of("0,0", OCCUPIED, "0,1", OCCUPIED), flagsAround());
		collision.removeObject(X, Y, 0, 2, 1, 3, false);
		assertEquals(Map.of(), flagsAround());

		collision.blockFloor(X, Y, 0);
		assertEquals(Map.of("0,0", FLOOR_BLOCKED), flagsAround());
		collision.unblockFloor(X, Y, 0);
		assertEquals(Map.of(), flagsAround());
	}

	/**
	 * Tests straight steps against walls and objects.
	 */
	@Test
	public void testStraightSteps() {
		for (Direction direction : Direction.values()) {
			assertTrue(collision.traversable(X, Y, 0, direction), "open ground, " + direction);
		}

		collision.addWall(X, Y, 0, 0, 0, false); // the west edge of (X, Y)
		assertFalse(collision.traversable(X, Y, 0, Direction.WEST), "through the wall from inside");
		assertFalse(collision.traversable(X - 1, Y, 0, Direction.EAST), "through the wall from outside");
		assertTrue(collision.traversable(X, Y, 0, Direction.EAST));
		assertTrue(collision.traversable(X - 1, Y, 0, Direction.NORTH), "along the wall");
		collision.removeWall(X, Y, 0, 0, 0, false);

		collision.addObject(X + 1, Y, 0, 1, 1, 0, true);
		assertFalse(collision.traversable(X, Y, 0, Direction.EAST), "into an object");
		assertTrue(collision.traversable(X + 1, Y, 0, Direction.EAST), "out of an object");
	}

	/**
	 * Tests diagonal steps: blocked by the corner tile, or by either of the
	 * straight steps they cut.
	 */
	@Test
	public void testDiagonalSteps() {
		collision.addObject(X + 1, Y, 0, 1, 1, 0, false);
		assertFalse(collision.traversable(X, Y, 0, Direction.NORTH_EAST), "cutting past an object to the east");
		assertFalse(collision.traversable(X, Y, 0, Direction.SOUTH_EAST));
		assertTrue(collision.traversable(X, Y, 0, Direction.NORTH_WEST));
		collision.removeObject(X + 1, Y, 0, 1, 1, 0, false);

		collision.addWall(X, Y, 0, 1, 1, false); // a post at the north-east corner of (X, Y)
		assertFalse(collision.traversable(X, Y, 0, Direction.NORTH_EAST), "through the post");
		assertTrue(collision.traversable(X, Y, 0, Direction.NORTH));
		assertTrue(collision.traversable(X, Y, 0, Direction.EAST));
		assertFalse(collision.traversable(X + 1, Y + 1, 0, Direction.SOUTH_WEST), "through the post from the other side");
	}

	/**
	 * Tests that tiles without map data are blocked once a map is loaded,
	 * and that nothing is before.
	 */
	@Test
	public void testNoMap() {
		assertEquals(NO_MAP, collision.getFlags(X + 64, Y, 0));
		assertFalse(collision.traversable(X / 64 * 64 + 63, Y, 0, Direction.EAST), "off the edge of the map");
		assertEquals(NO_MAP, collision.getFlags(-5, -5, 0));

		CollisionMap empty = new CollisionMap(new RegionRepository());
		assertEquals(0, empty.getFlags(X, Y, 0));
		assertTrue(empty.traversable(X, Y, 0, Direction.NORTH_EAST));
		collision.add(X + 64, Y, 0, OCCUPIED); // ignored: there is no map there
		assertEquals(NO_MAP, collision.getFlags(X + 64, Y, 0));
	}

	/**
	 * Tests reaching an object or character: on a side, not a corner, with
	 * no wall between and the side not barred.
	 */
	@Test
	public void testReachedObject() {
		assertTrue(collision.reachedObject(X - 1, Y, 0, X, Y, 1, 1, 0), "west side");
		assertTrue(collision.reachedObject(X, Y + 1, 0, X, Y, 1, 1, 0), "north side");
		assertTrue(collision.reachedObject(X, Y, 0, X, Y, 1, 1, 0), "on it");
		assertFalse(collision.reachedObject(X - 1, Y - 1, 0, X, Y, 1, 1, 0), "a corner");
		assertFalse(collision.reachedObject(X - 2, Y, 0, X, Y, 1, 1, 0), "too far");
		assertTrue(collision.reachedObject(X + 2, Y + 1, 0, X, Y, 2, 2, 0), "beside a 2 by 2 object");

		collision.addWall(X, Y, 0, 0, 0, false); // between (X - 1, Y) and (X, Y)
		assertFalse(collision.reachedObject(X - 1, Y, 0, X, Y, 1, 1, 0), "through a wall");
		assertFalse(collision.reachedObject(X - 1, Y, 0, X, Y, 1, 1, 8), "a barred side");
	}

	/**
	 * Tests reaching walls and wall decoration.
	 */
	@Test
	public void testReachedWall() {
		// a straight wall on the west edge: reached from the west, or along it
		assertTrue(collision.reachedWall(X - 1, Y, 0, X, Y, 0, 0));
		assertTrue(collision.reachedWall(X, Y + 1, 0, X, Y, 0, 0));
		assertFalse(collision.reachedWall(X + 1, Y, 0, X, Y, 0, 0));
		assertFalse(collision.reachedWall(X - 1, Y, 0, X, Y, 1, 0), "corner posts are never reached");
		assertTrue(collision.reachedWall(X + 1, Y, 0, X, Y, 9, 0), "a diagonal wall, from a side");

		assertTrue(collision.reachedWallDecoration(X + 1, Y, 0, X, Y, 6, 0));
		assertTrue(collision.reachedWallDecoration(X - 1, Y, 0, X, Y, 7, 0), "type 7 faces the other way");
		assertFalse(collision.reachedWallDecoration(X - 1, Y, 0, X, Y, 4, 0), "straight decoration is never reached");
	}

}
