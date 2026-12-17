package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jruby.embed.LocalContextScope;
import org.jruby.embed.ScriptingContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Tests the combat plugin's pure content: its formulas, equipment profiles
 * and area rules, by loading the plugin's own scripts into JRuby.
 */
public class TestCombatPlugin {

	/**
	 * The plugin's directory.
	 */
	private static final Path PLUGIN = Path.of("data", "plugins", "combat");

	/**
	 * The Ruby runtime holding the scripts.
	 */
	private static ScriptingContainer ruby;

	/**
	 * Loads the scripts which have no game-state dependencies.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeAll
	public static void loadScripts() throws IOException {
		ruby = new ScriptingContainer(LocalContextScope.SINGLETHREAD);
		for (String script : new String[] { "config.rb", "formulas.rb", "equipment.rb" }) {
			try (InputStream is = Files.newInputStream(PLUGIN.resolve(script))) {
				ruby.runScriptlet(is, script);
			}
		}
	}

	/**
	 * Evaluates a Ruby expression as an integer.
	 * @param expression The expression.
	 * @return The value.
	 */
	private static long integer(String expression) {
		return ((Number) ruby.runScriptlet(expression)).longValue();
	}

	/**
	 * Evaluates a Ruby expression as a floating point number.
	 * @param expression The expression.
	 * @return The value.
	 */
	private static double decimal(String expression) {
		return ((Number) ruby.runScriptlet(expression)).doubleValue();
	}

	/**
	 * Tests the maximum hit against known values.
	 */
	@Test
	public void testMaxHit() {
		// 99 strength, aggressive, an abyssal whip (+82): a well-known 25
		assertEquals(25, integer("Combat::Formulas.max_hit(99, 3, 82)"));
		// a new player punching
		assertEquals(1, integer("Combat::Formulas.max_hit(1, 0, 0)"));
	}

	/**
	 * Tests the hit chance on both sides of the attack/defence crossover.
	 */
	@Test
	public void testHitChance() {
		assertEquals(1 - 578.0 / 14082, decimal("Combat::Formulas.hit_chance(7040, 576)"), 1e-9);
		assertEquals(576 / 14082.0, decimal("Combat::Formulas.hit_chance(576, 7040)"), 1e-9);
		assertEquals(0, integer("Combat::Formulas.roll_damage(0.0, 10)"));
		for (int i = 0; i < 50; i++) {
			long damage = integer("Combat::Formulas.roll_damage(1.0, 10)");
			assertTrue(damage >= 0 && damage <= 10, "damage out of range: " + damage);
		}
	}

	/**
	 * Tests the weapon profiles derived from item names.
	 */
	@Test
	public void testWeaponProfiles() {
		assertEquals(45, integer("Combat::Equipment.weapon_profile('Rune scimitar').attack_bonus"));
		assertEquals(44, integer("Combat::Equipment.weapon_profile('Rune scimitar').strength_bonus"));
		assertEquals(4, integer("Combat::Equipment.weapon_profile('Rune scimitar').speed"));
		assertEquals(7, integer("Combat::Equipment.weapon_profile('Bronze 2h sword').speed"));
		assertEquals(407, integer("Combat::Equipment.weapon_profile('Bronze 2h sword').attack_animation"));
		assertEquals(5, integer("Combat::Equipment.weapon_profile('Mithril longsword').speed"));
		assertEquals(1658, integer("Combat::Equipment.weapon_profile('Abyssal whip').attack_animation"));
		assertEquals(422, integer("Combat::Equipment.weapon_profile(nil).attack_animation"));
		// an unknown weapon still gets a usable profile
		assertEquals(0, integer("Combat::Equipment.weapon_profile('Fishing rod').attack_bonus"));
	}

	/**
	 * Tests the armour defence derived from item names.
	 */
	@Test
	public void testArmourDefence() {
		assertEquals(82, integer("Combat::Equipment.armour_defence('Rune platebody')"));
		assertEquals(27, integer("Combat::Equipment.armour_defence('Rune full helm')"));
		assertEquals(5, integer("Combat::Equipment.armour_defence('Bronze sq shield')"));
		assertEquals(0, integer("Combat::Equipment.armour_defence('Cabbage')"));
		assertEquals(0, integer("Combat::Equipment.armour_defence(nil)"));
	}

	/**
	 * Tests the Wilderness level boundaries.
	 */
	@Test
	public void testWildernessLevel() {
		assertEquals(0, integer("Combat.wilderness_level(Position.new(3222, 3222, 0))"));
		assertEquals(1, integer("Combat.wilderness_level(Position.new(3100, 3520, 0))"));
		assertEquals(1, integer("Combat.wilderness_level(Position.new(3100, 3527, 0))"));
		assertEquals(2, integer("Combat.wilderness_level(Position.new(3100, 3528, 0))"));
		assertEquals(56, integer("Combat.wilderness_level(Position.new(3100, 3967, 0))"));
	}

}
