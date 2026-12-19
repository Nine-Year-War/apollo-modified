package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.security.PlayerCredentials;
import org.apollo.tools.InterfaceDumper;
import org.apollo.tools.InterfaceDumper.Component;

import org.jruby.embed.ScriptingContainer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Tests the combat plugin's game-independent content: its formulas, attack
 * styles, bonus table, weapons, specials and rules, by loading the plugin's
 * own scripts into JRuby. A few tests use players that are not logged in. When the 377 cache is present, it also checks the
 * plugin's interface ids against the cache's interfaces.
 */
public class TestCombatPlugin {

	/**
	 * The plugin's directory.
	 */
	private static final Path PLUGIN = Path.of("data", "plugins", "combat");

	/**
	 * The scripts loaded, in load order: all but the commands. The game's
	 * hooks ({@code on}, {@code schedule}) are replaced by ones that do
	 * nothing, so scripts that register hooks load too.
	 */
	private static final String[] SCRIPTS = { "config.rb", "state.rb", "styles.rb", "formulas.rb", "equipment.rb",
		"weapons.rb", "rules.rb", "specials.rb", "melee.rb", "death.rb", "combat.rb", "tabs.rb", "recovery.rb" };

	/**
	 * The cache the plugin's interface ids come from.
	 */
	private static final File CACHE = new File("data/fs/377");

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
		ruby.runScriptlet("java_import 'org.apollo.security.PlayerCredentials'");
		ruby.runScriptlet("java_import 'org.apollo.game.model.World'");
		ruby.runScriptlet("def on(*args, &block); end; def schedule(*args, &block); end");
		// a stand-in player which records what it is sent
		ruby.runScriptlet("""
				class FakePlayer
				  attr_reader :equipment, :sent
				  def initialize
				    @equipment = Java::OrgApolloGameModel::Inventory.new(14)
				    @attributes = {}
				    @sent = []
				  end
				  def get_attribute(key) = @attributes[key]
				  def set_attribute(key, value) = @attributes[key] = value
				  def send(event) = @sent << event
				end""");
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
	 * Tests the hit chance with the best of two attack rolls (the dragon
	 * scimitar's special): known values, and always better than one roll.
	 */
	@Test
	public void testBestOfTwoHitChance() {
		assertEquals(2 / 3.0, decimal("Combat::Formulas.hit_chance(100, 100, 2)"), 1e-9);
		assertEquals(1 / 3.0, decimal("Combat::Formulas.hit_chance(50, 100, 2)"), 1e-9);
		assertEquals(1 - 0.25 / 3, decimal("Combat::Formulas.hit_chance(100, 50, 2)"), 1e-9);
		assertEquals(0, decimal("Combat::Formulas.hit_chance(0, 100, 2)"), 1e-9);
		assertEquals(1, decimal("Combat::Formulas.hit_chance(100, 0, 2)"), 1e-9);
		int[][] pairs = { { 7040, 576 }, { 576, 7040 }, { 3000, 3000 }, { 3000, 3500 }, { 3500, 3000 } };
		for (int[] pair : pairs) {
			String args = pair[0] + ", " + pair[1];
			double one = decimal("Combat::Formulas.hit_chance(" + args + ")");
			double two = decimal("Combat::Formulas.hit_chance(" + args + ", 2)");
			assertTrue(two > one, "best of two for " + args + ": " + two + " <= " + one);
		}
		// one roll is the usual formula
		assertEquals(decimal("Combat::Formulas.hit_chance(3000, 3500)"), decimal("Combat::Formulas.hit_chance(3000, 3500, 1)"), 0);
	}

	/**
	 * Tests the attack styles.
	 */
	@Test
	public void testStyles() {
		assertEquals(3, integer("Combat::Styles.find('aggressive').strength_boost"));
		assertEquals(3, integer("Combat::Styles.find('controlled').trained_skills.size"));
		assertNull(ruby.runScriptlet("Combat::Styles.find('nonsense')"));
		assertEquals("accurate,aggressive,defensive,controlled,rapid,longrange", string("Combat::Styles.names.join(',')"));
	}

	/**
	 * Tests the bonus table against well-known items, and adding bonuses.
	 */
	@Test
	public void testBonusTable() {
		String table = "Combat::Equipment.source";
		assertTrue(integer(table + ".size") > 900);
		// rune scimitar: +7 stab, +45 slash, -2 crush, +44 strength
		assertEquals(7, integer(table + ".bonuses(1333).stab"));
		assertEquals(45, integer(table + ".bonuses(1333).attack(:slash)"));
		assertEquals(-2, integer(table + ".bonuses(1333).crush"));
		assertEquals(44, integer(table + ".bonuses(1333).strength"));
		// abyssal whip and rune platebody
		assertEquals(82, integer(table + ".bonuses(4151).slash"));
		assertEquals(72, integer(table + ".bonuses(1127).defence(:crush)"));
		assertEquals(-30, integer(table + ".bonuses(1127).magic"));
		// an item without bonuses
		assertEquals(0, integer(table + ".bonuses(995).strength"));
		assertEquals(109, integer("(Combat::Bonuses.of(defence_slash: 82) + Combat::Bonuses.of(defence_slash: 27)).defence(:slash)"));
		assertEquals(0, integer("Combat::Bonuses::NONE.strength"));
	}

	/**
	 * Tests that items get the right weapon class and overrides. The ids are
	 * arbitrary but distinct, since profiles are cached by id.
	 */
	@Test
	public void testWeaponProfiles() {
		assertEquals("Scimitar", weapon(1, "Rune scimitar", "weapon_class.name"));
		assertEquals("4", weapon(1, "Rune scimitar", "speed"));
		assertEquals("5", weapon(2, "Mithril longsword", "speed"));
		assertEquals("2423", weapon(2, "Mithril longsword", "weapon_class.interface"));
		assertEquals("2h sword", weapon(3, "Bronze 2h sword", "weapon_class.name"));
		assertEquals("7", weapon(3, "Bronze 2h sword", "speed"));
		assertEquals("12290", weapon(4, "Abyssal whip", "weapon_class.interface"));
		assertEquals("1658", weapon(4, "Abyssal whip", "weapon_class.stances.first.animation"));
		assertEquals("1665", weapon(5, "Granite maul", "attack_animation(0)"));
		assertEquals("7", weapon(5, "Granite maul", "speed"));
		assertEquals("Dagger", weapon(6, "Dragon dagger(p)", "weapon_class.name"));
		assertEquals("Spear", weapon(7, "Dragon spear(kp)", "weapon_class.name"));
		assertEquals("Thrown", weapon(8, "Rune thrownaxe", "weapon_class.name"));
		assertEquals("Pickaxe", weapon(9, "Rune pickaxe", "weapon_class.name"));
		assertEquals("Axe", weapon(10, "Rune axe", "weapon_class.name"));
		assertEquals("Battleaxe", weapon(11, "Dharoks greataxe", "weapon_class.name"));
		assertEquals("7", weapon(11, "Dharoks greataxe", "speed"));
		assertEquals("Warhammer", weapon(12, "Addy warhammer", "weapon_class.name"));
		assertEquals("ranged", weapon(13, "Magic shortbow", "weapon_class.combat_style"));
		assertEquals("Crossbow", weapon(14, "Phoenix crossbow", "weapon_class.name"));
		assertEquals("Staff", weapon(15, "Staff of air", "weapon_class.name"));
		assertEquals("Sword", weapon(16, "Excalibur", "weapon_class.name"));
		// anything else in the weapon slot fights like a scimitar
		assertEquals("Scimitar", weapon(17, "Rubber chicken", "weapon_class.name"));
		assertEquals("3", string("Combat::Weapons::UNARMED.weapon_class.stances.size"));
		assertEquals("crush", string("Combat::Weapons::UNARMED.weapon_class.stances.first.attack_type"));
	}

	/**
	 * Tests weapons' attack animations, one per stance, and the stand, walk
	 * and run animations they give their wielder.
	 */
	@Test
	public void testWeaponAnimations() {
		// the dragon dagger thrusts to stab and lunge, and slashes to slash
		assertEquals("402,402,390,402", weapon(18, "Dragon dagger", "attack_animations.join(',')"));
		assertEquals("402,402,390,402", weapon(19, "Dragon dagger(s)", "attack_animations.join(',')"));
		assertEquals("Slash", weapon(18, "Dragon dagger", "weapon_class.stances[2].name"));
		assertEquals("412,412,451,412", weapon(20, "Rune dagger", "attack_animations.join(',')"));
		assertEquals("1665,1665,1665", weapon(5, "Granite maul", "attack_animations.join(',')"));
		assertEquals("422,423,422", string("Combat::Weapons::UNARMED.attack_animations.join(',')"));

		assertEquals("1832,1660,1661", weapon(4, "Abyssal whip", "movement.then { |m| [m.stand, m.walk, m.run].join(',') }"));
		assertEquals("2561,2562,2563", weapon(3, "Bronze 2h sword", "movement.then { |m| [m.stand, m.walk, m.run].join(',') }"));
		assertEquals("1662,1663,1664", weapon(5, "Granite maul", "movement.then { |m| [m.stand, m.walk, m.run].join(',') }"));
		assertEquals("809,1146,1210", weapon(15, "Staff of air", "movement.then { |m| [m.stand, m.walk, m.run].join(',') }"));
		assertEquals("809,1146,1210", weapon(21, "Guthans warspear", "movement.then { |m| [m.stand, m.walk, m.run].join(',') }"));
		assertEquals("2065", weapon(11, "Dharoks greataxe", "movement.stand"));
		assertEquals("823", weapon(4, "Abyssal whip", "movement.stand_turn"));
		assertEquals("true", weapon(1, "Rune scimitar", "movement.equals(MovementAnimations::DEFAULT)"));
		assertEquals("true", string("Combat::Weapons::UNARMED.movement.equals(MovementAnimations::DEFAULT)"));

		assertEquals("raised", string("begin; Combat::Weapons.attack_animations(Combat::Weapons::CLASSES[:dagger], "
				+ "{ attack_animations: [1] }); 'not raised'; rescue ArgumentError; 'raised'; end"));
	}

	/**
	 * Gets a property of an item's weapon profile.
	 * @param id The item's id.
	 * @param name The item's name.
	 * @param property The property, as a Ruby method chain.
	 * @return The value, as a string.
	 */
	private static String weapon(int id, String name, String property) {
		return string("Combat::Weapons.profile(" + id + ", '" + name + "')." + property);
	}

	/**
	 * Tests the combat tab buttons: each belongs to one tab, at its index.
	 */
	@Test
	public void testStanceButtons() {
		assertEquals("Scimitar,1", string("Combat::Weapons.button(2432).then { |c, i| [c.name, i].join(',') }"));
		assertEquals("Unarmed,2", string("Combat::Weapons.button(5861).then { |c, i| [c.name, i].join(',') }"));
		assertNull(ruby.runScriptlet("Combat::Weapons.button(2458)"));
		long buttons = integer("Combat::Weapons::CLASSES.values.uniq(&:interface).sum { |c| c.stances.size }");
		assertEquals(buttons, integer("Combat::Weapons::BUTTONS.size"));
	}

	/**
	 * Tests the special attack definitions.
	 */
	@Test
	public void testSpecials() {
		assertEquals(2, integer("Combat::Specials::BY_ITEM[1215].hits"));
		assertEquals(25, integer("Combat::Specials::BY_ITEM[5698].energy"));
		assertEquals("instant", string("Combat::Specials::BY_ITEM[4153].kind"));
		assertEquals("shove", string("Combat::Specials::BY_ITEM[1249].kind"));
		assertEquals("true", string("Combat::Specials::BY_ITEM[1377].immediate?"));
		assertEquals(100, integer("Combat::Specials::BY_ITEM[1377].energy"));
		// a special's multipliers raise its max hit: 1.5 x 20 for a dragon mace hit
		assertEquals(30, integer("(20 * Combat::Specials::BY_ITEM[1434].damage).floor"));
		// every special belongs to a weapon whose tab has a special bar
		String names = "{ 1215 => 'Dragon dagger', 1231 => 'Dragon dagger(p)', 5680 => 'Dragon dagger(+)', "
				+ "5698 => 'Dragon dagger(s)', 1305 => 'Dragon longsword', 1434 => 'Dragon mace', 4587 => 'Dragon scimitar', "
				+ "3204 => 'Dragon halberd', 4151 => 'Abyssal whip', 4153 => 'Granite maul', 1249 => 'Dragon spear', "
				+ "1263 => 'Dragon spear(p)', 3176 => 'Dragon spear(kp)', 5716 => 'Dragon spear(+)', 5730 => 'Dragon spear(s)', "
				+ "1377 => 'Dragon battleaxe', 35 => 'Excalibur' }";
		assertEquals("true", string("(" + names + ".keys.sort == Combat::Specials::BY_ITEM.keys.sort)"));
		assertEquals("true", string(names + ".all? { |id, name| "
				+ "Combat::Weapons.profile(100_000 + id, name).weapon_class.special_bar }"));

		// the abyssal whip: half its energy, then the maximum hit or nothing
		assertEquals(50, integer("Combat::Specials::BY_ITEM[4151].energy"));
		assertEquals("all_or_nothing", string("Combat::Specials::BY_ITEM[4151].outcome"));
		// the dragon scimitar: 10% more accurate, rolled twice
		assertEquals(1.1, decimal("Combat::Specials::BY_ITEM[4587].accuracy"), 1e-9);
		assertEquals(2, integer("Combat::Specials::BY_ITEM[4587].accuracy_rolls"));
		assertEquals("roll", string("Combat::Specials::BY_ITEM[4587].outcome"));
		assertEquals(1, integer("Combat::Specials::BY_ITEM[1215].accuracy_rolls"));
	}

	/**
	 * Tests the all-or-nothing roll: only ever 0 or the maximum, each about
	 * half the time.
	 */
	@Test
	public void testAllOrNothing() {
		ruby.runScriptlet("$random = Random.new(1006)");
		long max = 0;
		int rolls = 4000;
		for (int i = 0; i < rolls; i++) {
			long damage = integer("Combat::Formulas.roll_all_or_nothing(Combat::ALL_OR_NOTHING_CHANCE, 25, $random)");
			assertTrue(damage == 0 || damage == 25, "damage " + damage);
			max += damage == 25 ? 1 : 0;
		}
		assertEquals(0.5, max / (double) rolls, 0.03);
	}

	/**
	 * Tests the specials' rolls through the melee style, between two unarmed
	 * players: the whip's gives 0 or the maximum hit, both of them, and the
	 * dragon scimitar's double roll works.
	 */
	@Test
	public void testSpecialRolls() {
		ruby.runScriptlet("""
				$a = Player.new(PlayerCredentials.new('attacker', 'pw', 0, 0), Position.new(3222, 3222, 0))
				$b = Player.new(PlayerCredentials.new('victim', 'pw', 0, 0), Position.new(3223, 3222, 0))
				$random = Random.new(377)""");
		long max = integer("Combat::Melee.max_hit($a)");
		Set<Long> seen = new HashSet<>();
		for (int i = 0; i < 200; i++) {
			seen.add(integer("Combat::Melee.roll($a, $b, Combat::Weapons.stance_for($a), "
					+ "Combat::Specials::BY_ITEM[4151], $random)"));
			long damage = integer("Combat::Melee.roll($a, $b, Combat::Weapons.stance_for($a), "
					+ "Combat::Specials::BY_ITEM[4587], $random)");
			assertTrue(damage >= 0 && damage <= max, "dragon scimitar damage " + damage);
		}
		assertEquals(Set.of(0L, max), seen);
	}

	/**
	 * Tests the dragon scimitar's effect: its victim stops running and cannot
	 * run for 17 ticks (10.2 seconds); anything but a player is left alone.
	 */
	@Test
	public void testSeverStopsRunning() {
		ruby.runScriptlet("""
				$victim = Player.new(PlayerCredentials.new('victim', 'pw', 0, 0), Position.new(3222, 3222, 0))
				$victim.run_energy.set_enabled(true)
				Combat::Specials::SEVER.call(nil, $victim)""");
		assertEquals("false,true,17", string("[$victim.run_energy.enabled?, $victim.run_energy.disabled?, "
				+ "$victim.run_energy.disabled_ticks].join(',')"));
		assertEquals("false", string("$victim.run_energy.set_enabled(true)"));
		assertEquals(17, integer("Combat::SEVER_NO_RUN_TICKS"));
		assertNull(ruby.runScriptlet("Combat::Specials::SEVER.call(nil, Object.new)"));
	}

	/**
	 * Checks the plugin's interface ids against the 377 cache: every style
	 * button sets config 43 to its index on its own tab, every special bar
	 * and button is on its tab, and the bonus text and auto retaliate buttons
	 * are where the plugin expects them. Skipped without the cache.
	 * @throws Exception if the cache cannot be opened or read.
	 */
	@Test
	public void testInterfaceIdsMatchCache() throws Exception {
		Assumptions.assumeTrue(CACHE.isDirectory(), "the 377 cache is not in data/fs/377");
		List<Component> components = InterfaceDumper.load(CACHE);

		Object classes = ruby.runScriptlet("Combat::Weapons::CLASSES.values.uniq(&:interface).map { |c| "
				+ "[c.interface, c.name_text, c.model || -1, c.special_bar || -1, c.special_button || -1, c.stances.map(&:button)] }");
		for (Object entry : (List<?>) classes) {
			List<?> fields = (List<?>) entry;
			int tab = number(fields.get(0));
			assertEquals(tab, components.get(number(fields.get(1))).parent(), "name text on tab " + tab);
			assertEquals("%1", components.get(number(fields.get(1))).text(), "name text on tab " + tab);
			if (number(fields.get(2)) != -1) {
				assertEquals(6, components.get(number(fields.get(2))).type(), "weapon model on tab " + tab);
			}
			if (number(fields.get(3)) != -1) {
				Component bar = components.get(number(fields.get(3)));
				assertEquals(tab, bar.parent(), "special bar on tab " + tab);
				assertTrue(bar.hidden(), "special bar on tab " + tab + " starts hidden");
				Component button = components.get(number(fields.get(4)));
				assertEquals(tab, button.parent(), "special button on tab " + tab);
				assertEquals(1, button.optionType(), "special button on tab " + tab);
			}
			List<?> buttons = (List<?>) fields.get(5);
			for (int index = 0; index < buttons.size(); index++) {
				Component button = components.get(number(buttons.get(index)));
				String where = "style button " + button.id() + " on tab " + tab;
				assertEquals(tab, button.parent(), where);
				assertEquals(5, button.optionType(), where);
				assertArrayEquals(new int[] { 5, 43, 0 }, button.scripts()[0], where);
				assertArrayEquals(new int[] { 1, index }, button.comparators()[0], where);
			}
		}

		for (int id : new int[] { 1675, 1676, 1677, 1678, 1679, 1680, 1681, 1682, 1683, 1684, 1686, 1687 }) {
			assertEquals(1644, components.get(id).parent(), "bonus text " + id);
		}
		Set<Long> bonusIds = new HashSet<>();
		for (Object id : (List<?>) ruby.runScriptlet("Combat::BONUS_TEXT.values.map(&:first)")) {
			bonusIds.add(((Number) id).longValue());
		}
		assertEquals(12, bonusIds.size());

		assertArrayEquals(new int[] { 1, 0 }, components.get(150).comparators()[0], "auto retaliate on");
		assertArrayEquals(new int[] { 1, 1 }, components.get(151).comparators()[0], "auto retaliate off");
		assertTrue(Arrays.equals(new int[] { 5, 172, 0 }, components.get(150).scripts()[0]));
	}

	/**
	 * Converts a number from Ruby.
	 * @param value The number.
	 * @return The value as an int.
	 */
	private static int number(Object value) {
		return ((Number) value).intValue();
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

	/**
	 * Tests that a character's equipment bonuses are worked out once per
	 * equipment change, not on every attack, and again when the source
	 * changes.
	 */
	@Test
	public void testBonusesCached() {
		ruby.runScriptlet("$p = FakePlayer.new; $first = Combat::Equipment.bonuses_for($p)");
		assertEquals("true", string("Combat::Equipment.bonuses_for($p).equal?($first)"));
		assertEquals(0, integer("$first.slash"));

		ruby.runScriptlet("$p.equipment.set(EquipmentConstants::WEAPON, Java::OrgApolloGameModel::Item.new(1333))");
		assertEquals(45, integer("Combat::Equipment.bonuses_for($p).slash"));
		ruby.runScriptlet("$second = Combat::Equipment.bonuses_for($p)");
		assertEquals("true", string("Combat::Equipment.bonuses_for($p).equal?($second)"));

		ruby.runScriptlet("Combat::Equipment.source = Combat::Equipment.source");
		assertEquals("false", string("Combat::Equipment.bonuses_for($p).equal?($second)"));
		assertEquals("true", string("(Combat::Equipment.bonuses_for($p) == $second)"));
	}

	/**
	 * Tests that the equipment tab's bonus lines are only sent when they
	 * change: all twelve the first time, none when nothing changed, and only
	 * the four a rune scimitar changes when it is wielded.
	 */
	@Test
	public void testBonusTextSentWhenChanged() {
		ruby.runScriptlet("$p = FakePlayer.new; Combat::Tabs.refresh_bonuses($p)");
		assertEquals(12, integer("$p.sent.size"));
		ruby.runScriptlet("$p.sent.clear; Combat::Tabs.refresh_bonuses($p)");
		assertEquals(0, integer("$p.sent.size"));

		ruby.runScriptlet("$p.equipment.set(EquipmentConstants::WEAPON, Java::OrgApolloGameModel::Item.new(1333)); "
				+ "Combat::Tabs.refresh_bonuses($p)");
		assertEquals("Stab: +7|Slash: +45|Crush: -2|Strength: +44", string("$p.sent.map(&:text).join('|')"));
		assertEquals("1675,1676,1677,1686", string("$p.sent.map(&:interface_id).join(',')"));
	}

	/**
	 * Tests that recovery is spread over the ticks: over one period, every
	 * online player is due exactly once, and a tick only visits its share.
	 */
	@Test
	public void testRecoverySpread() {
		var repository = World.getWorld().getPlayerRepository();
		List<Player> added = new ArrayList<>();
		for (int i = 0; i < 120; i++) {
			Player player = new Player(new PlayerCredentials("r" + i, "pw", 0, 0), new Position(3222, 3222));
			assertTrue(repository.add(player));
			added.add(player);
		}
		try {
			ruby.runScriptlet("$due = Hash.new(0); $most = 0; (0...50).each { |tick| n = 0; "
					+ "Combat::Recovery.each_due(50, tick) { |p| $due[p.index] += 1; n += 1 }; $most = [$most, n].max }");
			assertEquals(120, integer("$due.size"));
			assertEquals("true", string("$due.values.all? { |count| count == 1 }"));
			assertEquals(3, integer("$most"));
		} finally {
			added.forEach(repository::remove);
		}
	}

}
