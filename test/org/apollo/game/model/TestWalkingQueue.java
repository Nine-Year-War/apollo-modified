package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.Test;

/**
 * Tests cutting a path short.
 */
public class TestWalkingQueue {

	/**
	 * The player, on open ground.
	 */
	private final Player player = new Player(new PlayerCredentials("walker", "pw", 0, 0), new Position(3222, 3222));

	/**
	 * Tests that a path is cut before the first tile asked about, even if it
	 * comes out again, and that the player stops there.
	 */
	@Test
	public void testCutBefore() {
		WalkingQueue queue = player.getWalkingQueue();
		queue.addFirstStep(new Position(3223, 3222));
		queue.addStep(new Position(3226, 3222));
		queue.addStep(new Position(3226, 3221));
		List<Position> cut = queue.cutBefore(tile -> tile.getX() == 3225);
		assertEquals(List.of(new Position(3225, 3222), new Position(3226, 3222), new Position(3226, 3221)), cut);
		assertEquals(2, queue.size());
		for (int i = 0; i < 4; i++) {
			queue.pulse();
		}
		assertEquals(new Position(3224, 3222), player.getPosition());

		// a click that is not in line with them connects by the steps they
		// took, not by those they never did (which would lead east)
		assertTrue(queue.addFirstStep(new Position(3222, 3221)));
		assertEquals(new Position(3223, 3221), queue.getNextPosition());
	}

	/**
	 * Tests a path that is left alone, and one that is cut at its first step.
	 */
	@Test
	public void testCutBeforeAllOrNothing() {
		WalkingQueue queue = player.getWalkingQueue();
		assertEquals(List.of(), queue.cutBefore(tile -> true), "nowhere to go");
		queue.addFirstStep(new Position(3225, 3222));
		assertEquals(List.of(), queue.cutBefore(tile -> tile.getY() == 3223));
		assertEquals(3, queue.size());
		assertEquals(3, queue.cutBefore(tile -> tile.getY() == 3222).size());
		assertEquals(0, queue.size());
	}

}
