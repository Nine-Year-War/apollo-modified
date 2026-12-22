package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * Tests the distances between positions, which decide who a player sees.
 */
public class TestPosition {

	/**
	 * Tests that a distance is the same whichever way it is measured. The
	 * longest delta was once signed, so anyone to the west or south was never
	 * far enough away to be out of view.
	 */
	@Test
	public void testDistancesAreSymmetrical() {
		Position centre = new Position(3222, 3222);
		int[][] offsets = { { 20, 3 }, { -20, 3 }, { 3, 20 }, { 3, -20 }, { -20, -20 }, { 0, 0 } };
		for (int[] offset : offsets) {
			Position other = new Position(3222 + offset[0], 3222 + offset[1]);
			int longest = Math.max(Math.abs(offset[0]), Math.abs(offset[1]));
			assertEquals(longest, centre.getLongestDelta(other));
			assertEquals(longest, other.getLongestDelta(centre));
			assertEquals(centre.getDistance(other), other.getDistance(centre));
			assertTrue(centre.isWithinDistance(other, longest));
			assertEquals(longest == 0, centre.isWithinDistance(other, longest - 1) || longest == 0);
		}
	}

}
