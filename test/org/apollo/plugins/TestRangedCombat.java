package org.apollo.plugins;

import static org.apollo.plugins.CombatHarness.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;

import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.World;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.region.GroundItem;
import org.apollo.game.model.region.GroundItems;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Tests ranged combat tick by tick: reach and line of sight, ammo, when hits
 * land, attack speeds and the bow specials.
 */
public class TestRangedCombat {

	/**
	 * Item ids.
	 */
	private static final int SHORTBOW = 841, MAGIC_SHORTBOW = 861, NEW_CRYSTAL_BOW = 4212, BRONZE_ARROW = 882,
			RUNE_ARROW = 892, BRONZE_DART = 806;

	/**
	 * The fight being tested.
	 */
	private CombatHarness fight;

	/**
	 * Starts a fight with the attacker at (3222, 3222) and the target some
	 * tiles east, the attacker holding a weapon and ammo.
	 * @param distance How far east the target is.
	 * @param weapon The weapon.
	 * @param ammo The ammo, or -1 for none.
	 * @return The fight.
	 * @throws IOException if a script cannot be read.
	 */
	private CombatHarness fight(int distance, int weapon, int ammo) throws IOException {
		fight = new CombatHarness(new Position(3222, 3222), new Position(3222 + distance, 3222));
		// no item definitions in tests: name the weapons' profiles
		fight.ruby.runScriptlet("{ 841 => 'Shortbow', 861 => 'Magic shortbow', 4212 => 'New crystal bow', "
				+ "806 => 'Bronze dart' }.each { |id, name| Combat::Weapons.profile(id, name) }");
		wield(fight.attacker, WEAPON, weapon, weapon == BRONZE_DART ? 2 : 1);
		if (ammo != -1) {
			wield(fight.attacker, ARROWS, ammo, 10);
		}
		return fight;
	}

	/**
	 * Ends the fight.
	 */
	@AfterEach
	public void end() {
		if (fight != null) {
			fight.close();
		}
	}

	/**
	 * Evaluates a Ruby integer expression.
	 * @param script The expression.
	 * @return The value.
	 */
	private long integer(String script) {
		return ((Number) fight.ruby.runScriptlet(script)).longValue();
	}

	/**
	 * Tests a shot from where the attacker stands: fired on the click, an
	 * arrow used, and the hit landing when the arrow does, 3 ticks later at 5
	 * tiles (it lands on cycle 41 + 5 x 5 = 66).
	 */
	@Test
	public void testShotLandsWithTheArrow() throws IOException {
		fight(5, SHORTBOW, BRONZE_ARROW);
		long clicked = fight.tick(true);
		assertEquals(clicked, fight.lastAttack());
		assertEquals(new Position(3222, 3222), fight.attacker.getPosition(), "fired without moving");
		assertEquals(9, amount(fight.attacker, ARROWS));
		assertEquals(1, fight.pending());
		fight.ticks(2);
		assertEquals(1, fight.pending(), "still in the air");
		long landed = fight.tick(false);
		assertEquals(clicked + 3, landed);
		assertEquals(0, fight.pending(), "landed");
		assertEquals(landed, integer("Combat::State.get($target, Combat::State::LAST_HIT_TICK)"));
	}

	/**
	 * Tests the arrows landing under the target with their hits: the
	 * shooter's alone at first, the next joining the pile, and none from a
	 * shot whose arrow breaks.
	 */
	@Test
	public void testArrowsLandUnderTheTarget() throws IOException {
		fight(5, SHORTBOW, BRONZE_ARROW);
		makeGround();
		GroundItems ground = World.getWorld().getGroundItems();
		Position under = new Position(3227, 3222);
		fight.ruby.runScriptlet("Combat::Hits.random = Object.new.tap { |r| def r.rand(*) = 0.5 }"); // never breaks
		try {
			fight.tick(true);
			fight.ticks(2);
			assertEquals(List.of(), ground.getItems(under), "still in the air");
			fight.tick(false);
			List<GroundItem> landed = ground.getItems(under);
			assertEquals(1, landed.size());
			GroundItem arrows = landed.get(0);
			assertEquals(BRONZE_ARROW, arrows.getId());
			assertEquals(1, arrows.getAmount());
			assertEquals(fight.attacker.getEncodedName(), arrows.getOwner());
			assertFalse(arrows.isVisibleTo(fight.target), "the shooter's alone at first");

			fight.ticks(4); // the next shot lands
			assertEquals(List.of(arrows), ground.getItems(under));
			assertEquals(2, arrows.getAmount(), "joined the pile");

			fight.ruby.runScriptlet("Combat::Hits.random = Object.new.tap { |r| def r.rand(*) = 0.1 }"); // always breaks
			fight.ticks(4);
			assertEquals(2, arrows.getAmount());
			assertEquals(7, amount(fight.attacker, ARROWS), "three shots fired");
		} finally {
			fight.ruby.runScriptlet("Combat::Hits.random = Random");
		}
	}

	/**
	 * Makes the ground under the fight, for arrows to land on.
	 */
	private static void makeGround() {
		ItemDefinition[] definitions = new ItemDefinition[8000];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		definitions[BRONZE_ARROW].setStackable(true);
		ItemDefinition.init(definitions);
		World.getWorld().getRegionRepository().createSquare(50, 50);
	}

	/**
	 * Tests when hits land by distance: on the first tick at or after the
	 * projectile's arrival cycle (30 cycles a tick), never the attack's own.
	 */
	@Test
	public void testHitDelays() throws IOException {
		fight(1, SHORTBOW, BRONZE_ARROW);
		long[] arrows = { 2, 2, 2, 2, 3, 3, 3, 3, 3, 3, 4 };
		for (int distance = 0; distance <= 10; distance++) {
			assertEquals(arrows[distance], integer("Combat::Ranged.ticks_until(Combat::Ammo::ARROW_FLIGHT.arrival("
					+ distance + "))"), "arrow at " + distance);
		}
		assertEquals(2, integer("Combat::Ranged.ticks_until(Combat::Ammo::THROWN_FLIGHT.arrival(5))"));
		assertEquals(3, integer("Combat::Ranged.ticks_until(Combat::Ammo::THROWN_FLIGHT.arrival(6))"));
		assertEquals(1, integer("Combat::Ranged.ticks_until(0)"));
	}

	/**
	 * Tests walking into range: a shortbow reaches 7 tiles, so from 10 away
	 * the attacker walks 3 tiles and shoots on the tick it arrives, then
	 * stays.
	 */
	@Test
	public void testWalksIntoRange() throws IOException {
		fight(10, SHORTBOW, BRONZE_ARROW);
		long clicked = fight.tick(true);
		assertEquals(-1, fight.lastAttack());
		fight.tick(false);
		long arrived = fight.tick(false);
		assertEquals(3225, fight.attacker.getPosition().getX(), "7 tiles from the target");
		assertEquals(clicked + 2, arrived);
		assertEquals(arrived, fight.lastAttack(), "shot on arrival");
		fight.ticks(3);
		assertEquals(3225, fight.attacker.getPosition().getX(), "stays in range");
	}

	/**
	 * Tests that longrange reaches 2 tiles further.
	 */
	@Test
	public void testLongrange() throws IOException {
		fight(9, SHORTBOW, BRONZE_ARROW);
		assertEquals(7, integer("Combat::Ranged.range($attacker)"));
		fight.ruby.runScriptlet("Combat::Weapons.choose_stance($attacker, 2)");
		assertEquals(9, integer("Combat::Ranged.range($attacker)"));
		long clicked = fight.tick(true);
		assertEquals(clicked, fight.lastAttack(), "in range at 9 tiles");
	}

	/**
	 * Tests that a projectile-blocking object in the way sends the attacker
	 * round it until it can see the target.
	 */
	@Test
	public void testNoLineOfSight() throws IOException {
		fight(5, SHORTBOW, BRONZE_ARROW);
		World.getWorld().getRegionRepository().createSquare(50, 50);
		World.getWorld().getCollisionMap().addObject(3224, 3222, 0, 1, 1, 0, true);
		long clicked = fight.tick(true);
		for (int i = 0; i < 4 && fight.lastAttack() == -1; i++) {
			fight.tick(false);
		}
		assertTrue(fight.lastAttack() >= clicked, "shot once in sight");
		Position from = fight.attacker.getPosition();
		assertNotEquals(new Position(3222, 3222), from, "moved for a clear shot");
		assertTrue(World.getWorld().getCollisionMap().hasLineOfSight(from.getX(), from.getY(), 0, 3227, 3222));
	}

	/**
	 * Tests that a fence (a wall that only stops walking) does not stop a
	 * shot: the attacker fires across it at once.
	 */
	@Test
	public void testShootsOverFence() throws IOException {
		fight(3, SHORTBOW, BRONZE_ARROW);
		World.getWorld().getRegionRepository().createSquare(50, 50);
		World.getWorld().getCollisionMap().addWall(3224, 3222, 0, 0, 0, false);
		long clicked = fight.tick(true);
		assertEquals(clicked, fight.lastAttack());
		assertEquals(new Position(3222, 3222), fight.attacker.getPosition());
	}

	/**
	 * Tests that a bow with no ammo, or ammo it does not take, does not
	 * start a fight; a better bow takes the same ammo.
	 */
	@Test
	public void testAmmoChecks() throws IOException {
		fight(3, SHORTBOW, -1);
		fight.tick(true);
		assertFalse(fight.fighting(), "no ammo");
		assertEquals(-1, fight.lastAttack());

		wield(fight.attacker, ARROWS, RUNE_ARROW, 10);
		fight.tick(true);
		assertFalse(fight.fighting(), "a plain shortbow cannot fire rune arrows");

		wield(fight.attacker, WEAPON, MAGIC_SHORTBOW, 1);
		long clicked = fight.tick(true);
		assertEquals(clicked, fight.lastAttack(), "a magic shortbow can");
	}

	/**
	 * Tests that the crystal bow needs no ammo.
	 */
	@Test
	public void testCrystalBow() throws IOException {
		fight(5, NEW_CRYSTAL_BOW, -1);
		long clicked = fight.tick(true);
		assertEquals(clicked, fight.lastAttack());
		assertEquals(70, integer("Combat::Ranged.ammo_type($attacker).strength"));
	}

	/**
	 * Tests that thrown weapons are used up: two darts, two throws (3 ticks
	 * apart), and the slot is empty.
	 */
	@Test
	public void testThrownWeaponsAreUsedUp() throws IOException {
		fight(2, BRONZE_DART, -1);
		long clicked = fight.tick(true);
		assertEquals(clicked, fight.lastAttack());
		assertEquals(1, amount(fight.attacker, WEAPON));
		long second = fight.ticks(3);
		assertEquals(clicked + 3, second);
		assertEquals(second, fight.lastAttack());
		assertEquals(0, amount(fight.attacker, WEAPON), "the last dart thrown");
	}

	/**
	 * Tests that rapid fires a tick sooner: a shortbow every 3 ticks, not 4.
	 */
	@Test
	public void testRapid() throws IOException {
		fight(3, SHORTBOW, BRONZE_ARROW);
		fight.ruby.runScriptlet("Combat::Weapons.choose_stance($attacker, 1)");
		assertEquals(3, integer("Combat.attack_speed($attacker)"));
		long clicked = fight.tick(true);
		assertEquals(clicked + 3, fight.ticks(3));
		assertEquals(clicked + 3, fight.lastAttack());
	}

	/**
	 * Tests the magic shortbow's special: 55% energy, two arrows, two hits
	 * landing together.
	 */
	@Test
	public void testSnapshot() throws IOException {
		fight(4, MAGIC_SHORTBOW, BRONZE_ARROW);
		fight.ruby.runScriptlet("Combat::Specials.set_active($attacker, true)");
		fight.tick(true);
		assertEquals(8, amount(fight.attacker, ARROWS));
		assertEquals(45, integer("Combat::Specials.energy($attacker)"));
		assertEquals(2, integer("Combat::Hits.instance_variable_get(:@due).values.flatten.first.damages.size"));
	}

	/**
	 * Tests the Seercull's Soulshot: each hit lowers the victim's Magic by the
	 * damage dealt, as it lands.
	 */
	@Test
	public void testSoulshot() throws IOException {
		fight(4, SHORTBOW, BRONZE_ARROW);
		fight.target.getSkillSet().setSkill(org.apollo.game.model.Skill.MAGIC,
				new org.apollo.game.model.Skill(org.apollo.game.model.SkillSet.getExperienceForLevel(99), 99, 99));
		fight.ruby.runScriptlet("Combat::Specials::BY_ITEM[6724].on_hit.call($attacker, $target, 12)");
		assertEquals(87, fight.target.getSkillSet().getSkill(org.apollo.game.model.Skill.MAGIC).getCurrentLevel());
		assertEquals(100, integer("Combat::Specials::BY_ITEM[6724].energy"));
	}

	/**
	 * Tests that hits in flight at a character are forgotten when it
	 * respawns: they belong to its last life.
	 */
	@Test
	public void testRespawnForgetsHitsInFlight() throws IOException {
		fight(5, SHORTBOW, BRONZE_ARROW);
		fight.tick(true);
		assertEquals(1, fight.pending());
		fight.ruby.runScriptlet("Combat.respawn($target)");
		assertEquals(0, fight.pending());
	}

	/**
	 * Tests that the task landing hits runs before every other task (as Java
	 * sees it), and that a hit that fails is logged and does not stop the
	 * others, or the task.
	 */
	@Test
	public void testLanderIsSafe() throws IOException {
		fight(5, SHORTBOW, BRONZE_ARROW);
		Object lander = fight.ruby.runScriptlet("Combat::Hits::Lander.new");
		assertEquals(-1, ((org.apollo.game.scheduling.ScheduledTask) lander).getOrder());

		// a broken hit (no victim) due on the same tick as the real shot, and first in line
		fight.ruby.runScriptlet("Combat::Hits.queue(4, $attacker, nil, [1], Combat::Styles.find('rapid'))");
		long clicked = fight.tick(true);
		assertEquals(2, fight.pending());
		fight.ticks(3);
		assertEquals(0, fight.pending(), "the broken hit was dropped, the real one landed");
		assertEquals(clicked + 3, integer("Combat::State.get($target, Combat::State::LAST_HIT_TICK)"));
		fight.tick(true);
		assertEquals(1, fight.pending(), "and the lander still runs");
	}

	/**
	 * Tests that a hit in the air lands after the attacker logs out, without
	 * experience or retaliation.
	 */
	@Test
	public void testHitLandsAfterLogout() throws IOException {
		fight(5, SHORTBOW, BRONZE_ARROW);
		long clicked = fight.tick(true);
		World.getWorld().unregister(fight.attacker);
		assertFalse(fight.attacker.isActive());
		fight.ticks(3);
		assertEquals(0, fight.pending());
		assertEquals(clicked + 3, integer("Combat::State.get($target, Combat::State::LAST_HIT_TICK)"));
		assertNull(fight.target.getAction(), "no retaliation against someone gone");
		assertEquals(0, integer("$attacker.skill_set.get_skill(Java::OrgApolloGameModel::Skill::RANGED).experience.to_i"));
	}

	/**
	 * Tests hits that fail, as badly as they can: only they are lost. One task
	 * lands every hit on the server, and the scheduler stops a task that
	 * fails for good.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testFailingHits() throws IOException {
		fight(5, SHORTBOW, BRONZE_ARROW);
		String[] failures = { "raise 'for this test'", "raise java.lang.NoSuchMethodError.new('for this test')", "rand", "exit" };
		try {
			for (String failure : failures) {
				fight.target.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.MAXIMUM_EXP, 99, 99));
				wield(fight.attacker, ARROWS, BRONZE_ARROW, 10);
				fight.ruby.runScriptlet("$failing = Object.new; $failed = 0; "
						+ "def $failing.rand(*) = ($failed += 1; " + (failure.equals("rand") ? "rand + 1" : failure) + "); "
						+ "Combat::Hits.random = $failing");
				fight.tick(true);
				fight.ticks(8);
				assertTrue(integer("$failed") > 0, failure);
				fight.ruby.runScriptlet("Combat::Hits.random = Random");
				fight.ticks(8);
				fight.attacker.stopAction();
				fight.ticks(8);
				assertEquals(0, fight.pending(), "hits land again after: " + failure);
			}
		} finally {
			fight.ruby.runScriptlet("Combat::Hits.random = Random");
		}
	}

	/**
	 * Tests three shots landing on one tick, of which the first fails as it
	 * leaves its ammo: that arrow is lost, and nothing of the others is.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testFailingAmmo() throws IOException {
		fight(5, SHORTBOW, BRONZE_ARROW);
		makeGround();
		fight.target.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.MAXIMUM_EXP, 99, 99));
		try {
			fight.ruby.runScriptlet("$failing = Object.new; $drops = 0; "
					+ "def $failing.rand(*) = ($drops += 1) == 1 ? raise(java.lang.NoSuchMethodError.new('for this test')) : 1; "
					+ "Combat::Hits.random = $failing; "
					+ "3.times { Combat::Hits.queue(1, $attacker, $target, [2], Combat::Weapons.stance_for($attacker).style, ammo: "
					+ BRONZE_ARROW + ") }");
			fight.tick(false);
			assertEquals(3, integer("$drops"));
			assertEquals(93, fight.target.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel());
			assertEquals(2, World.getWorld().getGroundItems().getItems(fight.target.getPosition()).stream()
					.filter(item -> item.getId() == BRONZE_ARROW).mapToInt(GroundItem::getAmount).sum());
		} finally {
			fight.ruby.runScriptlet("Combat::Hits.random = Random");
		}
	}

}
