package org.apollo.game.model.region;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.apollo.game.model.Direction;
import org.apollo.game.model.Position;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the path finder, which searches as the client does: straight and
 * diagonal paths, detours round walls, stopping beside a character, the
 * nearest tile when the destination cannot be reached, and paths the client
 * would not find.
 */
public class TestPathFinder {

	/**
	 * Where the paths start.
	 */
	private static final Position START = new Position(3232, 3232);

	/**
	 * The collision map.
	 */
	private CollisionMap collision;

	/**
	 * The path finder.
	 */
	private PathFinder finder;

	/**
	 * Creates an open map square around the start.
	 */
	@BeforeEach
	public void createMap() {
		RegionRepository regions = new RegionRepository();
		for (int x = 49; x <= 51; x++) {
			for (int y = 49; y <= 51; y++) {
				regions.createSquare(x, y);
			}
		}
		collision = new CollisionMap(regions);
		finder = new PathFinder(collision);
	}

	/**
	 * Makes a position on plane 0.
	 * @param dx The x offset from the start.
	 * @param dy The y offset from the start.
	 * @return The position.
	 */
	private static Position at(int dx, int dy) {
		return new Position(START.getX() + dx, START.getY() + dy);
	}

	/**
	 * Tests paths in the open: a straight line, and a path in two legs with a
	 * waypoint where the direction changes. Of the equally short paths, the
	 * client's search order (west, east, south, north, then the diagonals)
	 * picks east first, then diagonally.
	 */
	@Test
	public void testOpenGround() {
		assertEquals(List.of(at(5, 0)), finder.findTile(START, at(5, 0), false));
		assertEquals(List.of(at(3, 0), at(6, 3)), finder.findTile(START, at(6, 3), false));
		assertEquals(List.of(), finder.findTile(START, START, false), "already there");
	}

	/**
	 * Tests a detour round a wall, through the gap at its end.
	 */
	@Test
	public void testDetour() {
		for (int dy = -5; dy <= 4; dy++) {
			collision.addWall(START.getX() + 3, START.getY() + dy, 0, 0, 0, false); // a wall on the west edge of x + 3
		}
		List<Position> path = finder.findTile(START, at(6, 0), false);
		assertNotNull(path);
		assertEquals(at(6, 0), path.get(path.size() - 1));
		assertTrue(path.stream().anyMatch(p -> p.getY() >= START.getY() + 5), "round the north end: " + path);
		Position previous = START;
		for (Position waypoint : path) {
			for (Position step = previous; !step.equals(waypoint); ) {
				int sx = Integer.signum(waypoint.getX() - step.getX());
				int sy = Integer.signum(waypoint.getY() - step.getY());
				Direction direction = Direction.fromDeltas(sx, sy);
				assertTrue(collision.traversable(step, direction), "every step can be walked: " + step + " " + direction);
				step = new Position(step.getX() + sx, step.getY() + sy);
			}
			previous = waypoint;
		}
	}

	/**
	 * Tests walking to a character: the path ends beside it, not on it, and
	 * not on the far side of a wall.
	 */
	@Test
	public void testToCharacter() {
		List<Position> path = finder.findObject(START, START.getX() + 5, START.getY(), 1, 1, 0);
		assertEquals(List.of(at(4, 0)), path, "beside it");

		collision.addWall(START.getX() + 5, START.getY(), 0, 0, 0, false); // its west side is walled
		path = finder.findObject(START, START.getX() + 5, START.getY(), 1, 1, 0);
		Position last = path.get(path.size() - 1);
		assertNotEquals(at(4, 0), last, "not through the wall");
		assertTrue(collision.reachedObject(last.getX(), last.getY(), 0, START.getX() + 5, START.getY(), 1, 1, 0));
	}

	/**
	 * Tests a destination that cannot be reached: no path, or with nearest,
	 * the reached tile around it with the shortest path (the first found, by
	 * x then y, as the client scans them).
	 */
	@Test
	public void testUnreachable() {
		Position box = at(8, 0);
		collision.addWall(box.getX(), box.getY(), 0, 2, 0, false); // west and north edges
		collision.addWall(box.getX(), box.getY(), 0, 2, 2, false); // east and south edges
		assertNull(finder.findTile(START, box, false));
		List<Position> nearest = finder.findTile(START, box, true);
		assertNotNull(nearest);
		assertEquals(at(7, -1), nearest.get(nearest.size() - 1), "the first of the closest tiles beside it");
	}

	/**
	 * Tests that a destination outside the client's 104 by 104 window has no
	 * path.
	 */
	@Test
	public void testOutsideWindow() {
		assertNull(finder.findTile(START, at(60, 0), false));
		assertNotNull(finder.findTile(START, at(50, 0), false));
	}

	/**
	 * Tests that searches are independent: a second search does not see the
	 * first's visited tiles.
	 */
	@Test
	public void testRepeatedSearches() {
		for (int i = 0; i < 100; i++) {
			assertEquals(List.of(at(5, 0)), finder.findTile(START, at(5, 0), false));
			assertEquals(List.of(at(-3, -3)), finder.findTile(START, at(-3, -3), false));
		}
	}

}
