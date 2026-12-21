package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;

import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.region.CollisionMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests chasing as the game does it: a click walks the client's path, round
 * anything in the way; once the target moves, the attacker follows it in
 * straight steps and can be stopped by an obstacle, until the player clicks
 * again.
 * <p>
 * The map: a wall along the west side of x = 3225, from y = 3219 to 3225,
 * open at both ends.
 */
public class TestChasing {

	/**
	 * The fight being tested.
	 */
	private CombatHarness fight;

	/**
	 * Builds the wall and starts a fight: the attacker unarmed at (3222,
	 * 3222), the target at (3224, 3222), west of the wall.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeEach
	public void start() throws IOException {
		fight = new CombatHarness(new Position(3222, 3222), new Position(3224, 3222));
		World.getWorld().getRegionRepository().createSquare(50, 50);
		CollisionMap collision = World.getWorld().getCollisionMap();
		for (int y = 3219; y <= 3225; y++) {
			collision.addWall(3225, y, 0, 0, 0, true);
		}
	}

	/**
	 * Ends the fight.
	 */
	@AfterEach
	public void end() {
		fight.close();
	}

	/**
	 * Fights until the first attack lands, next to the target.
	 */
	private void engage() {
		long clicked = fight.tick(true);
		assertEquals(clicked, fight.lastAttack(), "stepped next to the target and attacked");
		assertEquals(new Position(3223, 3222), fight.attacker.getPosition());
	}

	/**
	 * Tests that when the target slips behind the wall, the attacker follows
	 * it straight, up against the wall, and stays there.
	 */
	@Test
	public void testFollowerGetsStuck() {
		engage();
		fight.target.setPosition(new Position(3226, 3222)); // through a gap, as far as the attacker knows
		fight.ticks(6);
		assertEquals(new Position(3224, 3222), fight.attacker.getPosition(), "stuck against the wall");
		assertTrue(fight.fighting(), "still after the target");
	}

	/**
	 * Tests that clicking Attack again finds the way round the wall, and the
	 * attacker attacks when it gets there.
	 */
	@Test
	public void testClickingAgainGetsRound() {
		engage();
		long first = fight.lastAttack();
		fight.target.setPosition(new Position(3226, 3222));
		fight.ticks(3);
		assertEquals(new Position(3224, 3222), fight.attacker.getPosition());

		fight.tick(true);
		for (int i = 0; i < 12 && fight.lastAttack() == first; i++) {
			fight.tick(false);
		}
		assertNotEquals(first, fight.lastAttack(), "reached the target round the wall");
		Position at = fight.attacker.getPosition();
		assertTrue(at.getX() >= 3225, "on the target's side: " + at);
	}

	/**
	 * Tests that a target moving in the open is followed and stays in reach.
	 */
	@Test
	public void testFollowsInTheOpen() {
		engage();
		fight.target.setPosition(new Position(3224, 3218)); // south, clear of the wall
		long before = fight.lastAttack();
		fight.ticks(6);
		Position at = fight.attacker.getPosition();
		assertEquals(1, Math.abs(at.getX() - 3224) + Math.abs(at.getY() - 3218), "next to the target: " + at);
		assertTrue(fight.lastAttack() > before, "attacked again");
	}

	/**
	 * Tests a follower's steps: diagonal when off both axes, else along x,
	 * else along y, never onto the target, and none when walled in.
	 */
	@Test
	public void testFollowSteps() {
		assertEquals("3223,3223", step(3222, 3222, 3224, 3224), "diagonal");
		assertEquals("3223,3222", step(3222, 3222, 3223, 3223), "along x, not onto the target");
		assertEquals("3222,3223", step(3222, 3222, 3222, 3225), "along y");
		assertEquals("none", step(3224, 3222, 3227, 3222), "the wall");
		assertEquals("3224,3221", step(3224, 3222, 3227, 3218), "along y, the wall blocking the rest");
	}

	/**
	 * Gets the step a follower takes, as "x,y" or "none".
	 * @param x The follower's x coordinate.
	 * @param y The follower's y coordinate.
	 * @param targetX The target's x coordinate.
	 * @param targetY The target's y coordinate.
	 * @return The step.
	 */
	private String step(int x, int y, int targetX, int targetY) {
		return (String) fight.ruby.runScriptlet("s = Combat::Chase.follow_step(Position.new(" + x + ", " + y
				+ "), Position.new(" + targetX + ", " + targetY + ")); s ? \"#{s.x},#{s.y}\" : 'none'");
	}

	/**
	 * Tests that clicking an unreachable target again at once does not search
	 * again (a search that finds nothing explores everything in reach), but
	 * does once the target moves.
	 */
	@Test
	public void testFailedSearchIsRemembered() {
		CollisionMap collision = World.getWorld().getCollisionMap();
		collision.addWall(3224, 3222, 0, 0, 0, true);
		collision.addWall(3224, 3222, 0, 0, 1, true);
		collision.addWall(3224, 3222, 0, 0, 3, true);
		fight.tick(true);
		Object failed = fight.ruby.runScriptlet("Combat::State.get($attacker, Combat::State::CHASE_FAILED)");
		assertNotNull(failed);
		fight.tick(true);
		assertSame(failed, fight.ruby.runScriptlet("Combat::State.get($attacker, Combat::State::CHASE_FAILED)"),
				"not searched again");
		fight.target.setPosition(new Position(3224, 3218));
		fight.tick(true);
		assertTrue(fight.fighting(), "searched again for the moved target, and found it");
	}

	/**
	 * Tests that a target walled in on every side cannot be attacked: the
	 * fight ends at once.
	 */
	@Test
	public void testUnreachable() {
		CollisionMap collision = World.getWorld().getCollisionMap();
		collision.addWall(3224, 3222, 0, 0, 0, true); // west
		collision.addWall(3224, 3222, 0, 0, 1, true); // north
		collision.addWall(3224, 3222, 0, 0, 3, true); // south
		fight.tick(true);
		fight.tick(false);
		assertFalse(fight.fighting());
		assertEquals(-1, fight.lastAttack());
	}

}
