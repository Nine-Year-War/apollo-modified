package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.security.PlayerCredentials;
import org.apollo.util.CharacterRepository;
import org.jruby.embed.ScriptingContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests when attacks happen, tick by tick, with two players fighting through
 * the real CombatAction, scheduler and walking queues, in the order a game
 * tick runs them: packets (starting the fight), scheduled tasks, movement.
 */
public class TestCombatTiming {

	/**
	 * The Ruby runtime holding the combat plugin.
	 */
	private static ScriptingContainer ruby;

	/**
	 * The attacker and the target.
	 */
	private Player attacker, target;

	/**
	 * Loads the combat plugin.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeAll
	public static void loadScripts() throws IOException {
		ruby = CombatScripts.load();
	}

	/**
	 * Puts two players in the world, the target with auto retaliate off so
	 * only the attacker attacks.
	 */
	@BeforeEach
	public void createPlayers() {
		attacker = new Player(new PlayerCredentials("timing1", "pw", 0, 0), new Position(3222, 3222));
		target = new Player(new PlayerCredentials("timing2", "pw", 0, 0), new Position(3223, 3222));
		CharacterRepository<Player> repository = World.getWorld().getPlayerRepository();
		assertTrue(repository.add(attacker) && repository.add(target));
		ruby.put("$attacker", attacker);
		ruby.put("$target", target);
		ruby.runScriptlet("Combat::State.set($target, Combat::State::AUTO_RETALIATE, false)");
	}

	/**
	 * Ends the fight and takes the players out of the world.
	 */
	@AfterEach
	public void removePlayers() {
		World.getWorld().getRegionRepository().clear();
		attacker.stopAction();
		target.stopAction();
		World.getWorld().getPidOrder().remove(attacker);
		World.getWorld().getPidOrder().remove(target);
		World.getWorld().getPlayerRepository().remove(attacker);
		World.getWorld().getPlayerRepository().remove(target);
	}

	/**
	 * Runs a game tick: the attacker clicks Attack first if asked, then the
	 * scheduled tasks run and the players move.
	 * @param clickAttack Whether the attacker clicks Attack on the target.
	 * @return The tick.
	 */
	private long tick(boolean clickAttack) {
		if (clickAttack) {
			ruby.runScriptlet("Combat.start($attacker, $target)");
		}
		World.getWorld().pulse();
		attacker.getWalkingQueue().pulse();
		target.getWalkingQueue().pulse();
		return World.getWorld().getTick();
	}

	/**
	 * Gets the tick the attacker last attacked on.
	 * @return The tick, or -1 if it has not attacked.
	 */
	private long lastAttack() {
		Object tick = attacker.getAttribute("combat.attack_anim_tick");
		return tick instanceof Number number ? number.longValue() : -1;
	}

	/**
	 * Tests that a player next to the target attacks on the tick they click,
	 * and again a weapon's speed later: the weapon's delay comes after an
	 * attack, never before the first.
	 */
	@Test
	public void testAdjacent() {
		long clicked = tick(true);
		assertEquals(clicked, lastAttack(), "attacked on the tick of the click");
		for (int i = 1; i < 4; i++) {
			tick(false);
			assertEquals(clicked, lastAttack(), "waiting for the weapon, tick " + i);
		}
		assertEquals(clicked + 4, tick(false));
		assertEquals(clicked + 4, lastAttack(), "attacked again 4 ticks later (unarmed)");
	}

	/**
	 * Tests that a player walking to the target attacks on the tick their
	 * step brings them into reach, not the tick after.
	 */
	@Test
	public void testAttacksOnArrival() {
		target.setPosition(new Position(3226, 3222));
		long clicked = tick(true);
		assertEquals(3223, attacker.getPosition().getX());
		assertEquals(-1, lastAttack());
		tick(false);
		assertEquals(3224, attacker.getPosition().getX());
		assertEquals(-1, lastAttack());
		long arrived = tick(false);
		assertEquals(3225, attacker.getPosition().getX(), "next to the target");
		assertEquals(clicked + 2, arrived);
		assertEquals(arrived, lastAttack(), "attacked on the tick it arrived");
	}

	/**
	 * Tests the same when running, two tiles a tick.
	 */
	@Test
	public void testAttacksOnArrivalRunning() {
		attacker.getRunEnergy().setEnabled(true);
		target.setPosition(new Position(3227, 3222));
		long clicked = tick(true);
		assertEquals(3224, attacker.getPosition().getX());
		assertEquals(-1, lastAttack());
		long arrived = tick(false);
		assertEquals(3226, attacker.getPosition().getX(), "next to the target");
		assertEquals(clicked + 1, arrived);
		assertEquals(arrived, lastAttack(), "attacked on the tick it arrived");
	}

	/**
	 * Tests that a target whose PID comes first has already moved when the
	 * attacker takes its turn: if its step brings it next to the attacker,
	 * the attacker attacks without moving.
	 */
	@Test
	public void testTargetWithLowerPidHasMoved() {
		World.getWorld().getPidOrder().add(attacker);
		World.getWorld().getPidOrder().add(target);
		while (target.getPid() > attacker.getPid()) {
			World.getWorld().getPidOrder().swap();
		}
		target.setPosition(new Position(3224, 3222));
		target.getWalkingQueue().addStep(new Position(3223, 3222));

		long clicked = tick(true);
		assertEquals(clicked, lastAttack(), "attacked the target where it stepped");
		assertEquals(3222, attacker.getPosition().getX(), "without moving");
		assertEquals(3223, target.getPosition().getX());
	}

	/**
	 * Tests that melee does not reach through a wall: the attacker walks round
	 * to an open side of the target (south: the client's search tries south
	 * before north) and attacks on the tick it gets there.
	 */
	@Test
	public void testNoAttackThroughWall() {
		World.getWorld().getRegionRepository().createSquare(50, 50);
		World.getWorld().getCollisionMap().addWall(3223, 3222, 0, 0, 0, false); // the target's west side
		long clicked = tick(true);
		assertEquals(-1, lastAttack(), "not through the wall");
		assertEquals(new Position(3222, 3221), attacker.getPosition(), "south, round the wall");
		long arrived = tick(false);
		assertEquals(new Position(3223, 3221), attacker.getPosition(), "on the target's south side");
		assertEquals(clicked + 1, arrived);
		assertEquals(arrived, lastAttack(), "attacked on arrival");
	}

}
