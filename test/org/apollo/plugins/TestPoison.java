package org.apollo.plugins;

import static org.apollo.plugins.CombatHarness.messages;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests poison: what it does and for how long, what inflicts it, curing it,
 * and its keeping through logging out, death and its poisoner's leaving.
 */
public class TestPoison {

	/**
	 * The ticks between one hit of poison and the next.
	 */
	private static final int PERIOD = 30;

	/**
	 * Ruby: stand-ins for Random whose rolls always and never come up.
	 */
	private static final String ALWAYS = "Object.new.tap { |r| def r.rand(range = nil) = range ? range.max : 0.0 }",
			NEVER = "Object.new.tap { |r| def r.rand(range = nil) = range ? range.min : 0.9999 }";

	/**
	 * The fight.
	 */
	private CombatHarness fight;

	/**
	 * The players, for brevity.
	 */
	private Player attacker, target;

	/**
	 * Puts two players at level 99 next to each other.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeEach
	public void start() throws IOException {
		fight = new CombatHarness(new Position(3221, 3222), new Position(3222, 3222));
		attacker = fight.attacker;
		target = fight.target;
		for (Player player : List.of(attacker, target)) {
			for (int skill = 0; skill < player.getSkillSet().size(); skill++) {
				player.getSkillSet().setSkill(skill, new Skill(13034431, 99, 99));
			}
		}
	}

	/**
	 * Puts everything back.
	 */
	@AfterEach
	public void end() {
		fight.ruby.runScriptlet("Combat::Poison.random = Random; Combat::Magic.random = Random");
		fight.close();
	}

	/**
	 * Evaluates a Ruby expression.
	 * @param script The expression.
	 * @return Its value.
	 */
	private Object ruby(String script) {
		return fight.ruby.runScriptlet(script);
	}

	/**
	 * Evaluates a Ruby boolean expression.
	 * @param script The expression.
	 * @return The value.
	 */
	private boolean is(String script) {
		return Boolean.TRUE.equals(ruby(script));
	}

	/**
	 * Gets the target's hitpoints.
	 * @return The current level.
	 */
	private int hitpoints() {
		return target.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel();
	}

	/**
	 * Tests poison from its first hit to its last: a hit every 30 ticks, five
	 * of each damage, and then nothing.
	 */
	@Test
	public void testWearsOff() {
		assertTrue(is("Combat::Poison.inflict($target, 3, $attacker)"));
		assertEquals(List.of("You have been poisoned!"), messages(target));
		int expected = 99;
		for (int damage : new int[] { 3, 3, 3, 3, 3, 2, 2, 2, 2, 2, 1, 1, 1, 1, 1 }) {
			fight.ticks(PERIOD - 1);
			assertEquals(expected, hitpoints(), "not before its time");
			fight.tick(false);
			assertEquals(expected -= damage, hitpoints());
		}
		assertTrue(messages(target).contains("The poison has worn off."));
		assertEquals(0L, ruby("Combat::Poison.waiting"));
		fight.ticks(3 * PERIOD);
		assertEquals(expected, hitpoints());
	}

	/**
	 * Tests a hit of poison that goes wrong: the next one comes all the same.
	 */
	@Test
	public void testAFailureIsNotTheEnd() {
		ruby("Combat::Poison.inflict($target, 3, $attacker)");
		ruby("class << Combat; alias_method :unbroken, :hurt; def hurt(*) = raise(java.lang.NoSuchMethodError.new('for this test')); end");
		try {
			fight.ticks(PERIOD);
		} finally {
			ruby("class << Combat; alias_method :hurt, :unbroken; remove_method :unbroken; end");
		}
		assertEquals(99, hitpoints());
		fight.ticks(PERIOD);
		assertEquals(96, hitpoints());
		assertEquals(1L, ruby("Combat::Poison.waiting"));
	}

	/**
	 * Tests the last hit of poison, which wears off with it: it still counts
	 * for whoever's poison it was.
	 */
	@Test
	public void testTheLastHit() {
		ruby("Combat::Poison.inflict($target, 1, $attacker); Combat::State.set($target, Combat::State::POISON, 1)");
		target.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(13034431, 1, 99));
		messages(target);
		messages(attacker);
		fight.ticks(PERIOD);
		assertTrue(is("Combat.dying?($target)"));
		assertEquals(List.of("You have defeated harness2!"), messages(attacker));
		assertFalse(messages(target).contains("The poison has worn off."), "death is what it was to them");
	}

	/**
	 * Tests poison on poison: stronger takes over, when the next hit was due;
	 * weaker, or as strong, does nothing.
	 */
	@Test
	public void testStrongest() {
		ruby("Combat::Poison.inflict($target, 4)");
		fight.ticks(10);
		assertFalse(is("Combat::Poison.inflict($target, 4)"));
		assertFalse(is("Combat::Poison.inflict($target, 2)"));
		assertTrue(is("Combat::Poison.inflict($target, 6)"));
		assertEquals(1L, ruby("Combat::Poison.waiting"));
		fight.ticks(PERIOD - 10);
		assertEquals(93, hitpoints());
		assertEquals(List.of("You have been poisoned!"), messages(target), "said once");
	}

	/**
	 * Tests a player poisoned, cured and poisoned again within a tick or two,
	 * who waits in the queue more than once: only one hit a period.
	 */
	@Test
	public void testNeverTwice() {
		for (int i = 0; i < 5; i++) {
			ruby("Combat::Poison.inflict($target, 4); Combat::Poison.cure($target); Combat::Poison.inflict($target, 4)");
			fight.tick(false);
			ruby("Combat::Poison.cure($target)");
		}
		ruby("Combat::Poison.inflict($target, 4)");
		fight.ticks(PERIOD);
		assertEquals(95, hitpoints());
		fight.ticks(PERIOD);
		assertEquals(91, hitpoints());
		assertEquals(1L, ruby("Combat::Poison.waiting"), "the queue does not grow");
	}

	/**
	 * Tests weapons: a poisoned one that does damage poisons, by its mark, if
	 * the roll says so; a clean one, or one that does no damage, never.
	 */
	@Test
	public void testWeapons() {
		Map<String, Long> marks = Map.of("Dragon dagger(p)", 4L, "Dragon dagger(+)", 5L, "Dragon dagger(s)", 6L,
				"Black spear(kp)", 6L);
		ruby("Combat::Poison.random = " + ALWAYS);
		marks.forEach((name, damage) -> {
			ruby("Combat::Poison.cure($target); Combat::Poison.from_weapon($attacker, $target, Combat::Weapons.profile(7999, '"
					+ name + "'))");
			assertEquals(damage * 5, ruby("Combat::Poison.level($target)"), name);
			ruby("Combat::Weapons.instance_variable_get(:@profiles)&.delete(7999)");
		});
		ruby("Combat::Poison.cure($target); Combat::Poison.from_weapon($attacker, $target, Combat::Weapons.profile(7998, 'Dragon dagger'))");
		assertFalse(is("Combat::Poison.poisoned?($target)"));
		ruby("Combat::Poison.random = " + NEVER);
		ruby("Combat::Poison.from_weapon($attacker, $target, Combat::Weapons.profile(7997, 'Iron dagger(s)'))");
		assertFalse(is("Combat::Poison.poisoned?($target)"));
	}

	/**
	 * Tests a fight with a poisoned dagger, from the first blow to the poison.
	 */
	@Test
	public void testFight() {
		ruby("Combat::Weapons.profile(5698, 'Dragon dagger(s)'); Combat::Poison.random = " + ALWAYS);
		attacker.getEquipment().set(EquipmentConstants.WEAPON, new Item(5698));
		ruby("Combat.start($attacker, $target)");
		for (int i = 0; i < 100 && !is("Combat::Poison.poisoned?($target)"); i++) {
			fight.tick(false);
			assertEquals(hitpoints() < 99, is("Combat::Poison.poisoned?($target)"), "from the first damage");
		}
		assertTrue(is("Combat::Poison.poisoned?($target)"));
		assertEquals(30L, ruby("Combat::Poison.level($target)"));
	}

	/**
	 * Tests ammo: each poisoned kind by its strength, and clean ammo not.
	 */
	@Test
	public void testAmmo() {
		ruby("Combat::Poison.random = " + ALWAYS);
		long[][] arrows = { { 883, 2 }, { 5616, 3 }, { 5622, 4 }, { 893, 2 }, { 882, 0 } };
		for (long[] arrow : arrows) {
			ruby("Combat::Poison.cure($target); Combat::Poison.from_ammo($attacker, $target, " + arrow[0] + ")");
			assertEquals(arrow[1] * 5, ruby("Combat::Poison.level($target)"), "arrow " + arrow[0]);
		}
		ruby("Combat::Poison.cure($target); Combat::Poison.from_ammo($attacker, $target, nil)");
		assertFalse(is("Combat::Poison.poisoned?($target)"));
	}

	/**
	 * Tests smoke spells: they poison when they hit.
	 */
	@Test
	public void testSmoke() {
		ruby("Combat::Poison.random = Combat::Magic.random = " + ALWAYS);
		ruby("Magic::Spellbooks.switch($attacker, :ancient); "
				+ "[560, 562, 556, 554, 565].each_with_index { |r, i| $attacker.inventory.set(i, Java::OrgApolloGameModel::Item.new(r, 100)) }");
		try {
			ruby("Combat.start($attacker, $target, Magic::Spells.find(:smoke_barrage))");
			fight.ticks(4);
			assertTrue(is("Combat::Poison.poisoned?($target)"));
			assertEquals(20L, ruby("Combat::Poison.level($target)"));
		} finally {
			ruby("Magic::Spellbooks.switch($attacker, :modern)");
		}
	}

	/**
	 * Tests the potions: each cures, keeps poison off for its time and no
	 * longer, and leaves a dose less, then a vial.
	 */
	@Test
	public void testAntipoison() {
		target.getInventory().set(4, new Item(177));
		ruby("Combat::Poison.inflict($target, 6)");
		messages(target);
		ruby("Combat::Antipoison.drink($target, 4, 177)");
		assertEquals(179, target.getInventory().get(4).getId());
		assertEquals(List.of("You drink some of your antipoison potion.", "You have 1 dose of potion left."), messages(target));
		assertFalse(is("Combat::Poison.inflict($target, 6)"));

		ruby("Combat::Antipoison.drink($target, 4, 179)");
		assertEquals(179, target.getInventory().get(4).getId(), "one at a time");
		fight.ticks(3);
		ruby("Combat::Antipoison.drink($target, 4, 177)");
		assertEquals(179, target.getInventory().get(4).getId(), "not what is in that slot");
		ruby("Combat::Antipoison.drink($target, 4, 179)");
		assertEquals(229, target.getInventory().get(4).getId());
		ruby("Combat::Antipoison.drink($target, 4, 229)");
		assertEquals(229, target.getInventory().get(4).getId());

		fight.ticks(5 * PERIOD - 4);
		assertTrue(is("Combat::Poison.immune?($target)"));
		fight.ticks(4);
		assertFalse(is("Combat::Poison.immune?($target)"));
		assertEquals(99, hitpoints());
		assertTrue(is("Combat::Poison.inflict($target, 6)"));
	}

	/**
	 * Tests immunity: a weaker potion does not cut a stronger one's short.
	 */
	@Test
	public void testLongestImmunity() {
		ruby("Combat::Poison.protect($target, 20); Combat::Poison.protect($target, 5)");
		assertEquals(-20L, ruby("Combat::Poison.level($target)"));
		ruby("Combat::Poison.protect($target, 40)");
		assertEquals(-40L, ruby("Combat::Poison.level($target)"));
		assertEquals(1L, ruby("Combat::Poison.waiting"));
	}

	/**
	 * Tests a kill by poison long after the fight: it is the poisoner's, once
	 * and with its death; respawning cures it.
	 */
	@Test
	public void testKill() {
		ruby("Combat::Poison.inflict($target, 6, $attacker); Combat::Specials.set_level($target, 3, 5)");
		fight.ticks(PERIOD - 1);
		assertFalse(target.isDead());
		messages(attacker);
		fight.tick(false);
		assertTrue(target.isDead());
		fight.ticks(10);
		assertFalse(target.isDead());
		assertEquals(99, hitpoints());
		assertEquals(1, messages(attacker).stream().filter(message -> message.contains("harness2")).count());
		assertFalse(is("Combat::Poison.poisoned?($target)"));
		fight.ticks(PERIOD);
		assertEquals(99, hitpoints());
		assertEquals(0L, ruby("Combat::Poison.waiting"));
	}

	/**
	 * Tests poison whose poisoner has logged out, or that nobody inflicted:
	 * it still hurts and kills.
	 */
	@Test
	public void testNobodys() {
		ruby("Combat::Poison.inflict($target, 6, $attacker); Combat::Specials.set_level($target, 3, 5)");
		World.getWorld().unregister(attacker);
		fight.ticks(PERIOD);
		assertTrue(target.isDead());
	}

	/**
	 * Tests logging out poisoned, and immune: the engine saves the number, and
	 * the next login goes on from it, a little of an immunity gone. What was
	 * waiting for the player who left goes when it is due.
	 */
	@Test
	public void testLoggingOut() {
		ruby("Combat::Poison.inflict($target, 6, $attacker)");
		assertTrue(is("Combat::State::POISON.then { |key| $target.get_attribute(key) == 30 }"));
		World.getWorld().unregister(target);
		fight.ticks(PERIOD);
		assertEquals(99, hitpoints(), "not whilst away");
		assertEquals(0L, ruby("Combat::Poison.waiting"));

		assertEquals(World.RegistrationStatus.OK, World.getWorld().register(target));
		ruby("$target.set_attribute(Combat::State::POISON, 30); Combat::Poison.resume($target)"); // as loaded
		fight.ticks(PERIOD);
		assertEquals(93, hitpoints());

		ruby("Combat::Poison.protect($target, 5); Combat::Poison.forget_all; Combat::Poison.resume($target)");
		assertEquals(-4L, ruby("Combat::Poison.level($target)"));
		ruby("4.times { Combat::Poison.forget_all; Combat::Poison.resume($target) }");
		assertFalse(is("Combat::Poison.immune?($target)"));
		assertEquals(0L, ruby("Combat::Poison.waiting"));
	}

}
