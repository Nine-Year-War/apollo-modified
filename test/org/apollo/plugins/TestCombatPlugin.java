package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jruby.embed.ScriptingContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Tests the combat plugin's game-independent content: its formulas, attack
 * styles, equipment estimates and rules, by loading the plugin's own scripts
 * into JRuby.
 */
public class TestCombatPlugin {

	/**
	 * The plugin's directory.
	 */
	private static final Path PLUGIN = Path.of("data", "plugins", "combat");

	/**
	 * The scripts which can be loaded without a running game, in load order.
	 */
	private static final String[] SCRIPTS = { "config.rb", "state.rb", "styles.rb", "formulas.rb", "equipment.rb", "rules.rb" };

	/**
	 * The Ruby runtime holding the scripts.
	 */
	private static ScriptingContainer ruby;

	/**
	 * Loads the scripts.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeAll
	public static void loadScripts() throws IOException {
		ruby = new ScriptingContainer();
		ruby.runScriptlet("java_import 'org.apollo.game.model.EquipmentConstants'");
		for (String script : SCRIPTS) {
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
	 * Evaluates a Ruby expression as a string.
	 * @param expression The expression.
	 * @return The value.
	 */
	private static String string(String expression) {
		return ruby.runScriptlet(expression + ".to_s").toString();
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
	 * Tests the attack styles.
	 */
	@Test
	public void testStyles() {
		assertEquals("accurate", string("Combat::Styles::DEFAULT.name"));
		assertEquals(3, integer("Combat::Styles.find('aggressive').strength_boost"));
		assertEquals(3, integer("Combat::Styles.find('controlled').trained_skills.size"));
		assertNull(ruby.runScriptlet("Combat::Styles.find('nonsense')"));
		assertEquals("accurate,aggressive,defensive,controlled", string("Combat::Styles.names.join(',')"));
	}

	/**
	 * Tests the weapon profiles and bonuses estimated from item names.
	 */
	@Test
	public void testWeaponEstimates() {
		String estimates = "Combat::Equipment::NameEstimates";
		String weaponSlot = "EquipmentConstants::WEAPON";
		assertEquals(45, integer(estimates + ".bonuses(0, 'Rune scimitar', " + weaponSlot + ").slash"));
		assertEquals(44, integer(estimates + ".bonuses(0, 'Rune scimitar', " + weaponSlot + ").strength"));
		assertEquals(4, integer(estimates + ".weapon(0, 'Rune scimitar').speed"));
		assertEquals("slash", string(estimates + ".weapon(0, 'Rune scimitar').attack_type"));
		assertEquals("stab", string(estimates + ".weapon(0, 'Iron dagger').attack_type"));
		assertEquals(7, integer(estimates + ".weapon(0, 'Bronze 2h sword').speed"));
		assertEquals(407, integer(estimates + ".weapon(0, 'Bronze 2h sword').attack_animation"));
		assertEquals(5, integer(estimates + ".weapon(0, 'Mithril longsword').speed"));
		assertEquals(1658, integer(estimates + ".weapon(0, 'Abyssal whip').attack_animation"));
		assertEquals(82, integer(estimates + ".bonuses(0, 'Abyssal whip', " + weaponSlot + ").slash"));
		assertEquals("crush", string("Combat::Equipment::UNARMED.attack_type"));
		// an unknown weapon still gets a usable profile, and no bonuses
		assertEquals(0, integer(estimates + ".bonuses(0, 'Fishing rod', " + weaponSlot + ").slash"));
		// metal ammunition is not scored as a melee weapon
		assertEquals(0, integer(estimates + ".bonuses(0, 'Bronze arrow', EquipmentConstants::ARROWS).slash"));
	}

	/**
	 * Tests the armour bonuses estimated from item names, and adding bonuses.
	 */
	@Test
	public void testArmourEstimates() {
		String estimates = "Combat::Equipment::NameEstimates";
		assertEquals(82, integer(estimates + ".bonuses(0, 'Rune platebody', EquipmentConstants::CHEST).defence_slash"));
		assertEquals(82, integer(estimates + ".bonuses(0, 'Rune platebody', EquipmentConstants::CHEST).defence(:crush)"));
		assertEquals(27, integer(estimates + ".bonuses(0, 'Rune full helm', EquipmentConstants::HAT).defence_stab"));
		assertEquals(5, integer(estimates + ".bonuses(0, 'Bronze sq shield', EquipmentConstants::SHIELD).defence_stab"));
		assertEquals(0, integer(estimates + ".bonuses(0, 'Cabbage', EquipmentConstants::CHEST).defence_stab"));
		assertEquals(109, integer("(Combat::Bonuses.of(defence_slash: 82) + Combat::Bonuses.of(defence_slash: 27)).defence(:slash)"));
		assertEquals(0, integer("Combat::Bonuses::NONE.strength"));
	}

	/**
	 * Tests the Wilderness level boundaries.
	 */
	@Test
	public void testWildernessLevel() {
		assertEquals(0, integer("Combat::Rules.wilderness_level(Position.new(3222, 3222, 0))"));
		assertEquals(1, integer("Combat::Rules.wilderness_level(Position.new(3100, 3520, 0))"));
		assertEquals(1, integer("Combat::Rules.wilderness_level(Position.new(3100, 3527, 0))"));
		assertEquals(2, integer("Combat::Rules.wilderness_level(Position.new(3100, 3528, 0))"));
		assertEquals(56, integer("Combat::Rules.wilderness_level(Position.new(3100, 3967, 0))"));
	}

}
