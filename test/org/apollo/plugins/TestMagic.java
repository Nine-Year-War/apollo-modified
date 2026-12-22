package org.apollo.plugins;

import static org.apollo.plugins.CombatHarness.WEAPON;
import static org.apollo.plugins.CombatHarness.wield;
import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.World;
import org.apollo.game.sync.block.GraphicBlock;
import org.apollo.game.sync.block.HitUpdateBlock;
import org.apollo.tools.InterfaceDumper;
import org.apollo.tools.InterfaceDumper.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Tests magic: the spells against the client's spellbooks, runes, what
 * casting needs, and fights through the real CombatAction, scheduler and
 * walking queues ({@link CombatHarness}): casting on a click and on arrival,
 * hits landing with the missile, splashes, effects, autocasting and the
 * spellbooks.
 */
public class TestMagic {

	/**
	 * The client's cache.
	 */
	private static final File CACHE = new File("data/fs/377");

	/**
	 * Item ids.
	 */
	private static final int AIR = 556, WATER = 555, EARTH = 557, FIRE = 554, MIND = 558, CHAOS = 562, DEATH = 560,
			BLOOD = 565, NATURE = 561, BODY = 559, LAW = 563, SOUL = 566, MIST = 4695, SMOKE = 4697, STEAM = 4694,
			STAFF_OF_AIR = 1381, ANCIENT_STAFF = 4675, SLAYERS_STAFF = 4170, SARADOMIN_CAPE = 2412,
			CHAOS_GAUNTLETS = 777, DRAGON_DAGGER = 1215;

	/**
	 * Ruby: a stand-in for Random whose rolls always hit for the most, and
	 * one whose spells always splash.
	 */
	private static final String ALWAYS_HITS = "Object.new.tap { |r| def r.rand(range = nil) = range ? range.max : 0.0 }",
			ALWAYS_SPLASHES = "Object.new.tap { |r| def r.rand(range = nil) = range ? range.max : 1.0 }";

	/**
	 * The fight being tested.
	 */
	private CombatHarness fight;

	/**
	 * Starts a fight with the attacker at (3222, 3222) and the target some
	 * tiles east, both at level 99 everywhere, the attacker's spells always
	 * hitting for the most unless a test says otherwise.
	 * @param distance How far east the target is.
	 * @return The fight.
	 * @throws IOException if a script cannot be read.
	 */
	private CombatHarness fight(int distance) throws IOException {
		fight = new CombatHarness(new Position(3222, 3222), new Position(3222 + distance, 3222));
		fight.ruby.runScriptlet("{ 1381 => 'Staff of air', 4675 => 'Ancient staff', 4170 => \"Slayer's staff\", "
				+ "2415 => 'Saradomin staff', 1215 => 'Dragon dagger' }.each { |id, name| Combat::Weapons.profile(id, name) }");
		fight.ruby.runScriptlet("Combat::Magic.random = " + ALWAYS_HITS);
		for (Player player : List.of(fight.attacker, fight.target)) {
			for (int skill = 0; skill < Skill.SLAYER + 1; skill++) {
				player.getSkillSet().setSkill(skill, new Skill(13034431, 99, 99));
			}
		}
		return fight;
	}

	/**
	 * Ends the fight and puts the rolls back.
	 */
	@AfterEach
	public void end() {
		if (fight != null) {
			fight.ruby.runScriptlet("Combat::Magic.random = Random");
			fight.ruby.runScriptlet("[$attacker, $target].each { |p| Magic::Spellbooks.switch(p, :modern) rescue nil }");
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
	 * Evaluates a Ruby expression giving a string, or nil.
	 * @param script The expression.
	 * @return The value.
	 */
	private String string(String script) {
		Object value = fight.ruby.runScriptlet(script);
		return value == null ? null : value.toString();
	}

	/**
	 * Evaluates a Ruby boolean expression.
	 * @param script The expression.
	 * @return The value.
	 */
	private boolean bool(String script) {
		return Boolean.TRUE.equals(fight.ruby.runScriptlet(script));
	}

	/**
	 * Copies a value from Ruby into plain Java: lists into lists, numbers
	 * into longs, the rest as they are.
	 * @param value The value.
	 * @return The copy.
	 */
	private static Object java(Object value) {
		if (value instanceof List<?> list) {
			List<Object> copy = new ArrayList<>();
			list.forEach(element -> copy.add(java(element)));
			return copy;
		}
		return value instanceof Number number ? (Object) number.longValue() : value;
	}

	/**
	 * Puts items in a player's inventory, one stack each.
	 * @param player The player.
	 * @param items Item ids and amounts, in pairs.
	 */
	private static void carry(Player player, int... items) {
		for (int i = 0; i < items.length; i += 2) {
			player.getInventory().set(i / 2, new Item(items[i], items[i + 1]));
		}
	}

	/**
	 * Gets how many of an item a player carries.
	 * @param player The player.
	 * @param id The item.
	 * @return The amount.
	 */
	private static int carried(Player player, int id) {
		int amount = 0;
		for (Item item : player.getInventory().getItems()) {
			if (item != null && item.getId() == id) {
				amount += item.getAmount();
			}
		}
		return amount;
	}

	/**
	 * The attacker casts a spell on the target, as the client's packet does.
	 * @param spell The spell's key.
	 */
	private void cast(String spell) {
		fight.ruby.runScriptlet("Combat.start($attacker, $target, Magic::Spells.find(:" + spell + "))");
	}

	/**
	 * Gets the target's current level in a skill.
	 * @param skill The skill.
	 * @return The level.
	 */
	private int level(int skill) {
		return fight.target.getSkillSet().getSkill(skill).getCurrentLevel();
	}

	// --- the spells against the client's cache ------------------------------

	/**
	 * Loads the interface components of the client's cache, by id.
	 * @return The components.
	 * @throws Exception if the cache cannot be read.
	 */
	private static Map<Integer, Component> components() throws Exception {
		Assumptions.assumeTrue(CACHE.isDirectory(), "the 377 cache is not in data/fs/377");
		return InterfaceDumper.load(CACHE).stream().filter(Objects::nonNull)
				.collect(Collectors.toMap(Component::id, component -> component, (a, b) -> a));
	}

	/**
	 * Tests every spell against its button on the client's spellbook: the
	 * button is on its book's interface, named for it, and its scripts (which
	 * light the spell up in the client) need the same Magic and other levels,
	 * the same staff and the same runes, each kind counted from the same
	 * combination runes and elemental staffs as runes.rb counts it.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testSpellsAgainstSpellbooks() throws Exception {
		Map<Integer, Component> components = components();
		fight(1);
		@SuppressWarnings("unchecked")
		List<List<Object>> spells = (List<List<Object>>) java(fight.ruby.runScriptlet("(Magic::Spells::ALL + [Magic::Spells::CHARGE] + Magic::Utility::ALL).map { |s| "
				+ "[s.button, Magic::Spellbooks::INTERFACES.fetch(s.book), s.name, s.level, s.skills.to_a, "
				+ "s.staff ? s.staff.ids : [], s.runes.map { |r, n| [r, n, Magic::Runes::COMBINED_IN[r].sort, "
				+ "Magic::Runes::STAFFS.fetch(r, []).sort] } + (s.respond_to?(:items) ? s.items.map { |i, n| [i, n, [], []] } : [])] }"));
		assertEquals(49 + 35, spells.size());
		for (List<Object> spell : spells) {
			int button = ((Number) spell.get(0)).intValue();
			String name = (String) spell.get(2);
			Component component = components.get(button);
			assertNotNull(component, name);
			assertEquals(((Number) spell.get(1)).intValue(), component.parent(), name + "'s book");
			String option = component.option().toLowerCase();
			assertTrue(option.isEmpty() || option.endsWith(name.toLowerCase()), name + " is " + component.option());

			List<List<Long>> levels = new ArrayList<>();
			List<Long> staffs = new ArrayList<>();
			Set<List<Object>> runes = new HashSet<>();
			for (int i = 0; i < component.scripts().length; i++) {
				int[] script = component.scripts()[i];
				int[] comparator = component.comparators()[i];
				assertEquals(3, comparator[0], name + ": counts are checked to be more than a value");
				long needed = comparator[1] + 1L;
				if (script[0] == 1) { // a current level
					levels.add(List.of((long) script[1], needed));
				} else if (script[0] == 4 && script[1] == 1688) { // a staff worn
					staffs.add((long) script[2]);
				} else { // a rune, its combination runes, then staffs giving it
					List<Long> combinations = new ArrayList<>(), giving = new ArrayList<>();
					for (int pc = 3; script[pc] != 0; pc += 3) {
						(script[pc] == 4 ? combinations : giving).add((long) script[pc + 2]);
					}
					combinations.sort(null);
					giving.sort(null);
					runes.add(List.of((long) script[2], needed, combinations, giving));
				}
			}
			@SuppressWarnings("unchecked")
			List<List<Object>> otherSkills = (List<List<Object>>) spell.get(4);
			List<List<Long>> expectedLevels = new ArrayList<>(List.of(List.of((long) Skill.MAGIC, ((Number) spell.get(3)).longValue())));
			otherSkills.forEach(skill -> expectedLevels.add(skill.stream().map(n -> (Long) n).toList()));
			assertEquals(new HashSet<>(expectedLevels), new HashSet<>(levels), name + "'s levels");
			assertEquals(spell.get(5), staffs, name + "'s staff");
			@SuppressWarnings("unchecked")
			Set<List<Object>> expectedRunes = new HashSet<>((List<List<Object>>) spell.get(6));
			assertEquals(expectedRunes, runes, name + "'s runes");
		}
	}

	/**
	 * Tests that every spell on either spellbook that is cast on something,
	 * and every button on them that needs a Magic level, is a spell magic has.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testEverySpell() throws Exception {
		Map<Integer, Component> components = components();
		fight(1);
		@SuppressWarnings("unchecked")
		List<Long> buttons = (List<Long>) fight.ruby.runScriptlet("(Magic::Spells::ALL + [Magic::Spells::CHARGE] + Magic::Utility::ALL).map(&:button)");
		Set<Integer> known = buttons.stream().map(Number::intValue).collect(Collectors.toSet());
		List<String> missing = components.values().stream()
				.filter(c -> c.parent() == 1151 || c.parent() == 12855)
				.filter(c -> c.optionType() == 2 || c.optionType() == 1 && c.scripts() != null
						&& Arrays.stream(c.scripts()).anyMatch(script -> script[0] == 1 && script[1] == Skill.MAGIC))
				.filter(c -> !known.contains(c.id())).map(c -> c.id() + " " + c.option()).toList();
		assertEquals(List.of(), missing);
	}

	/**
	 * Tests the autocast menus: each button magic knows is on its menu and
	 * shows its spell's icon from the spellbook, and every spell button on
	 * the menus is known.
	 * @throws Exception if the cache cannot be read.
	 */
	@Test
	public void testAutocastMenus() throws Exception {
		Map<Integer, Component> components = components();
		fight(1);
		@SuppressWarnings("unchecked")
		List<List<Object>> menus = (List<List<Object>>) java(fight.ruby.runScriptlet("Combat::Autocast::MENUS.to_a"));
		for (List<Object> menu : menus) {
			int id = ((Long) menu.get(0)).intValue();
			Set<Integer> shown = components.values().stream()
					.filter(c -> c.parent() == id && c.type() == 5 && c.optionType() == 1).map(Component::id)
					.collect(Collectors.toSet());
			@SuppressWarnings("unchecked")
			Set<Integer> known = ((List<Long>) menu.get(1)).stream().map(Long::intValue).collect(Collectors.toSet());
			assertEquals(shown, known, "the spells on menu " + id);
			for (int button : known) {
				long spell = integer("Magic::Spells.for_autocast_button(" + button + ").button");
				assertEquals(components.get((int) spell).text(), components.get(button).text(),
						"button " + button + " shows its spell's icon");
			}
		}
		for (long cancel : List.of(2004L, 12101L, 6161L)) {
			assertEquals("cancel", components.get((int) cancel).text());
		}
		// the staff tab's spell parts read config 108
		assertEquals(List.of(13, 108, 0, 0), List.of(components.get(349).scripts()[0][0],
				components.get(349).scripts()[0][1], components.get(349).scripts()[0][2], components.get(349).scripts()[0][3]));
		assertTrue(components.get(352).text().startsWith("(none set)"));
		assertEquals(328, components.get(353).parent());
	}

	// --- runes ----------------------------------------------------------------

	/**
	 * Tests counting runes: plain runes, combination runes counting for both
	 * their kinds, and staffs giving endless runes of their element.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testCountingRunes() throws IOException {
		fight(1);
		carry(fight.attacker, AIR, 3, MIST, 2, STEAM, 4);
		assertEquals(5, integer("Magic::Runes.count($attacker, Magic::Runes::AIR)"));
		assertEquals(6, integer("Magic::Runes.count($attacker, Magic::Runes::WATER)"), "mist and steam");
		assertEquals(4, integer("Magic::Runes.count($attacker, Magic::Runes::FIRE)"));
		assertEquals(0, integer("Magic::Runes.count($attacker, Magic::Runes::EARTH)"));
		wield(fight.attacker, WEAPON, STAFF_OF_AIR, 1);
		assertTrue(bool("Magic::Runes.count($attacker, Magic::Runes::AIR) == Float::INFINITY"));
		assertEquals("Mind", string("Magic::Runes.name(Magic::Runes.missing($attacker, [[Magic::Runes::AIR, 100], "
				+ "[Magic::Runes::MIND, 1]]))"));
	}

	/**
	 * Tests using runes up: none of a staff's element, plain runes before
	 * combination runes, and a combination rune counting for two kinds
	 * still needed before others.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testUsingRunes() throws IOException {
		fight(1);
		carry(fight.attacker, AIR, 5, MIST, 5);
		fight.ruby.runScriptlet("Magic::Runes.use($attacker, [[Magic::Runes::AIR, 3]])");
		assertEquals(2, carried(fight.attacker, AIR), "plain runes first");
		assertEquals(5, carried(fight.attacker, MIST));
		fight.ruby.runScriptlet("Magic::Runes.use($attacker, [[Magic::Runes::AIR, 3]])");
		assertEquals(0, carried(fight.attacker, AIR));
		assertEquals(4, carried(fight.attacker, MIST), "then a combination rune");
		assertNull(fight.attacker.getInventory().get(0), "a stack used up empties its slot");

		fight.attacker.getInventory().clear();
		carry(fight.attacker, SMOKE, 2, STEAM, 2, MIST, 1);
		fight.ruby.runScriptlet("Magic::Runes.use($attacker, [[Magic::Runes::AIR, 2], [Magic::Runes::WATER, 2]])");
		assertEquals(0, carried(fight.attacker, MIST), "the mist rune counts for both");
		assertEquals(1, carried(fight.attacker, SMOKE));
		assertEquals(1, carried(fight.attacker, STEAM));

		fight.attacker.getInventory().clear();
		carry(fight.attacker, AIR, 10, MIND, 10);
		wield(fight.attacker, WEAPON, STAFF_OF_AIR, 1);
		fight.ruby.runScriptlet("Magic::Runes.use($attacker, Magic::Spells.find(:wind_strike).runes)");
		assertEquals(10, carried(fight.attacker, AIR), "the staff gives air");
		assertEquals(9, carried(fight.attacker, MIND));
	}

	// --- what casting needs -------------------------------------------------

	/**
	 * Tests what casting needs: the spellbook, the levels, a staff, runes;
	 * and spells a target refuses.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testRefusals() throws IOException {
		fight(3);
		String refusal = "Magic.refusal($attacker, Magic::Spells.find(:%s))";
		carry(fight.attacker, AIR, 100, MIND, 100, DEATH, 100, CHAOS, 100, WATER, 100, BLOOD, 100, LAW, 100, EARTH, 100,
				BODY, 100, SOUL, 100);
		assertNull(string(refusal.formatted("wind_strike")));
		assertEquals("You can't cast that spell from this spellbook.", string(refusal.formatted("ice_barrage")));
		fight.attacker.getSkillSet().setSkill(Skill.MAGIC, new Skill(0, 40, 99));
		assertEquals("You need a Magic level of 41 to cast this spell.", string(refusal.formatted("wind_blast")));
		fight.attacker.getSkillSet().setSkill(Skill.MAGIC, new Skill(0, 99, 99));
		fight.attacker.getSkillSet().setSkill(Skill.SLAYER, new Skill(0, 54, 54));
		assertEquals("You need a Slayer level of 55 to cast this spell.", string(refusal.formatted("magic_dart")));
		fight.attacker.getSkillSet().setSkill(Skill.SLAYER, new Skill(0, 55, 55));
		assertEquals("You need to be wielding a Slayer's staff to cast this spell.", string(refusal.formatted("magic_dart")));
		wield(fight.attacker, WEAPON, SLAYERS_STAFF, 1);
		assertNull(string(refusal.formatted("magic_dart")));
		assertEquals("You do not have enough Fire runes to cast this spell.", string(refusal.formatted("fire_strike")));

		// the target's
		String target = "Combat::Magic.refusal($attacker, $target, Magic::Spells.find(:%s))";
		assertEquals("This spell only affects skeletons, zombies, ghosts and shades.",
				string(target.formatted("crumble_undead")));
		fight.target.getSkillSet().setSkill(Skill.ATTACK, new Skill(0, 90, 99));
		assertEquals("Your foe's attack has already been weakened.", string(target.formatted("stun")));
		fight.ruby.runScriptlet("Combat::State.set($target, Combat::State::TELEBLOCKED_UNTIL, Combat.tick + 10)");
		assertEquals("That player is already affected by this spell.", string(target.formatted("tele_block")));
	}

	// --- casting in a fight ---------------------------------------------------

	/**
	 * Tests a cast from where the attacker stands: on the click, the runes
	 * used and the spell's experience given; the hit landing when the missile
	 * does, 3 ticks later at 5 tiles (51 + 5 x 5 = 76 cycles); and the fight
	 * over after the one cast.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testCastLandsWithTheMissile() throws IOException {
		fight(5);
		carry(fight.attacker, AIR, 10, MIND, 10);
		double experience = fight.attacker.getSkillSet().getSkill(Skill.MAGIC).getExperience();
		cast("wind_strike");
		long clicked = fight.tick(false);
		assertEquals(clicked, fight.lastAttack());
		assertEquals(new Position(3222, 3222), fight.attacker.getPosition(), "cast without moving");
		assertEquals(9, carried(fight.attacker, AIR));
		assertEquals(9, carried(fight.attacker, MIND));
		assertEquals(5.5, fight.attacker.getSkillSet().getSkill(Skill.MAGIC).getExperience() - experience, 1e-9);
		assertFalse(fight.fighting(), "a spell from the book is cast once");
		assertEquals(1, fight.pending());
		assertEquals(clicked + 5, integer("Combat::State.get($attacker, Combat::State::NEXT_ATTACK_TICK)"));
		fight.ticks(2);
		assertEquals(1, fight.pending(), "still in the air");
		long landed = fight.tick(false);
		assertEquals(clicked + 3, landed);
		assertEquals(0, fight.pending());
		assertEquals(99 - 2, level(Skill.HITPOINTS), "the most a wind strike hits");
		assertEquals(5.5 + 2 * 2.0, fight.attacker.getSkillSet().getSkill(Skill.MAGIC).getExperience() - experience, 1e-9,
				"2 Magic experience a point of damage");
	}

	/**
	 * Tests when spells land by distance, and Iban Blast's later release.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testHitDelays() throws IOException {
		fight(1);
		long[] ticks = { 2, 2, 3, 3, 3, 3, 3, 3, 4, 4, 4 };
		for (int distance = 0; distance <= 10; distance++) {
			assertEquals(ticks[distance], integer("Combat::Ranged.ticks_until(Combat::Magic::FLIGHTS[:fire_wave].arrival("
					+ distance + "))"), "at " + distance);
		}
		assertEquals(3, integer("Combat::Ranged.ticks_until(Combat::Magic::FLIGHTS[:iban_blast].arrival(1))"));
	}

	/**
	 * Tests the impact: shown on the tick before the hit lands, with the
	 * delay that has the client play it on the missile's arrival cycle.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testImpactOnArrival() throws IOException {
		fight(5);
		carry(fight.attacker, FIRE, 10, AIR, 10, MIND, 10);
		cast("fire_strike"); // lands 3 ticks later, on cycle 76
		fight.tick(false);
		fight.target.getBlockSet().clear();
		fight.tick(false);
		assertFalse(fight.target.getBlockSet().contains(GraphicBlock.class), "not shown early");
		fight.tick(false);
		GraphicBlock impact = fight.target.getBlockSet().get(GraphicBlock.class);
		assertNotNull(impact, "shown the tick before it lands");
		assertEquals(101, impact.getGraphic().getId());
		assertEquals(76 - 2 * 30, impact.getGraphic().getDelay(), "the arrival cycle, sent 2 ticks after the missile");
		assertEquals(99, level(Skill.HITPOINTS), "not landed yet");
		fight.tick(false);
		assertTrue(fight.target.getBlockSet().contains(HitUpdateBlock.class));
	}

	/**
	 * Tests a splash: the splash graphic, no damage and no hit splat, but the
	 * target counts as attacked; the runes and the spell's experience are
	 * still spent.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testSplash() throws IOException {
		fight(2);
		fight.ruby.runScriptlet("Combat::Magic.random = " + ALWAYS_SPLASHES);
		carry(fight.attacker, AIR, 10, MIND, 10);
		cast("wind_strike");
		long cast = fight.tick(false);
		assertEquals(9, carried(fight.attacker, MIND));
		fight.target.getBlockSet().clear();
		fight.ticks(3);
		assertEquals(85, fight.target.getBlockSet().get(GraphicBlock.class).getGraphic().getId());
		assertFalse(fight.target.getBlockSet().contains(HitUpdateBlock.class), "no hit splat");
		assertEquals(99, level(Skill.HITPOINTS));
		assertEquals(cast + 3, integer("Combat::State.get($target, Combat::State::LAST_HIT_TICK)"));
	}

	/**
	 * Tests walking into range: 10 tiles reach, so from 12 away the attacker
	 * walks 2 tiles and casts on the tick it arrives, and stops there.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testWalksIntoRange() throws IOException {
		fight(12);
		carry(fight.attacker, AIR, 10, MIND, 10);
		cast("wind_strike");
		long clicked = fight.tick(false);
		assertEquals(-1, fight.lastAttack());
		long arrived = fight.tick(false);
		assertEquals(3224, fight.attacker.getPosition().getX(), "10 tiles from the target");
		assertEquals(clicked + 1, arrived);
		assertEquals(arrived, fight.lastAttack(), "cast on arrival");
		fight.ticks(2);
		assertEquals(3224, fight.attacker.getPosition().getX(), "casting stopped the walk");
	}

	/**
	 * Tests protection: Protect from Magic lets 60% of a player's spell
	 * through.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testProtectFromMagic() throws IOException {
		fight(1);
		carry(fight.attacker, FIRE, 10, AIR, 10, BLOOD, 10);
		fight.ruby.runScriptlet("Prayer.set_bits($target, Prayer::BY_KEY[:protect_from_magic].bit)");
		cast("fire_wave");
		fight.ticks(3);
		assertEquals(99 - 12, level(Skill.HITPOINTS), "60% of 20");
	}

	/**
	 * Tests max hits: Magic Dart's from the Magic level, chaos gauntlets on
	 * bolts, and a god spell with Charge and the god's cape.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testMaxHits() throws IOException {
		fight(1);
		String max = "Combat::Magic.max_hit($attacker, Magic::Spells.find(:%s))";
		fight.attacker.getSkillSet().setSkill(Skill.MAGIC, new Skill(0, 75, 99));
		assertEquals(17, integer(max.formatted("magic_dart")));
		assertEquals(12, integer(max.formatted("fire_bolt")));
		wield(fight.attacker, EquipmentConstants.HANDS, CHAOS_GAUNTLETS, 1);
		assertEquals(15, integer(max.formatted("fire_bolt")));
		assertEquals(16, integer(max.formatted("fire_blast")), "only bolts");
		assertEquals(0, integer(max.formatted("confuse")));
		assertEquals(20, integer(max.formatted("saradomin_strike")));
		fight.ruby.runScriptlet("Combat::State.set($attacker, Combat::State::CHARGED_UNTIL, Combat.tick + 10)");
		assertEquals(20, integer(max.formatted("saradomin_strike")), "charged, but no cape");
		wield(fight.attacker, EquipmentConstants.CAPE, SARADOMIN_CAPE, 1);
		assertEquals(30, integer(max.formatted("saradomin_strike")));
		assertEquals(20, integer(max.formatted("flames_of_zamorak")), "another god's");
	}

	/**
	 * Tests the magic defence of a player: 70% Magic, 30% Defence.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testDefenceRoll() throws IOException {
		fight(1);
		fight.target.getSkillSet().setSkill(Skill.MAGIC, new Skill(0, 90, 99));
		fight.target.getSkillSet().setSkill(Skill.DEFENCE, new Skill(0, 40, 99));
		// floor(0.7 x 90 + 0.3 x 40) = 75, with its stance's boost (accurate: none), no bonus
		assertEquals((75 + 8) * 64, integer("Combat::Magic.defence_roll($target)"));
	}

	// --- effects ----------------------------------------------------------------

	/**
	 * Tests freezing: Bind holds the target still for 8 ticks from when it
	 * lands, a second bind on it does nothing until FREEZE_IMMUNITY_TICKS
	 * after it thaws, and Protect from Magic halves it.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testFreeze() throws IOException {
		fight(1);
		carry(fight.attacker, EARTH, 100, WATER, 100, NATURE, 100);
		cast("bind"); // lands 2 ticks after the cast
		fight.ticks(2);
		long landed = fight.tick(false);
		assertTrue(fight.target.isMovementHeld());
		assertEquals(landed + 8, integer("Combat::State.get($target, Combat::State::FROZEN_UNTIL)"));
		assertFalse(fight.target.getBlockSet().contains(HitUpdateBlock.class), "Bind deals no damage");
		fight.target.getWalkingQueue().addStep(new Position(3224, 3222));
		fight.ticks(3);
		assertEquals(new Position(3223, 3222), fight.target.getPosition(), "held still");

		// thawed at landed + 8, immune until landed + 13
		while (World.getWorld().getTick() < landed + 8) {
			fight.tick(false);
		}
		assertFalse(fight.target.isMovementHeld());
		fight.ruby.runScriptlet("Combat::Magic.freeze($target, 8)");
		assertFalse(fight.target.isMovementHeld(), "immune for a while");
		fight.ticks(5);
		fight.ruby.runScriptlet("Prayer.set_bits($target, Prayer::BY_KEY[:protect_from_magic].bit)");
		fight.ruby.runScriptlet("Combat::Magic.freeze($target, 8)");
		assertTrue(fight.target.isMovementHeld());
		assertEquals(World.getWorld().getTick() + 4, integer("Combat::State.get($target, Combat::State::FROZEN_UNTIL)"),
				"halved by Protect from Magic");
	}

	/**
	 * Tests a frozen fighter: it cannot step into reach, but casts once its
	 * target is in reach.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testFrozenAttackerStillCasts() throws IOException {
		fight(12);
		carry(fight.attacker, AIR, 10, MIND, 10);
		fight.ruby.runScriptlet("Combat::Magic.freeze($attacker, 8)");
		cast("wind_strike");
		fight.ticks(2);
		assertEquals(new Position(3222, 3222), fight.attacker.getPosition(), "held still");
		assertEquals(-1, fight.lastAttack(), "out of reach");
		assertTrue(fight.fighting(), "the fight waits");
		fight.target.setPosition(new Position(3230, 3222));
		long cast = fight.tick(false);
		assertEquals(cast, fight.lastAttack(), "cast from where it stands");
	}

	/**
	 * Tests a curse lowering a stat, by a share of its level, once.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testCurse() throws IOException {
		fight(1);
		carry(fight.attacker, WATER, 10, EARTH, 10, BODY, 10);
		cast("confuse");
		fight.ticks(3);
		assertEquals(99 - 5, level(Skill.ATTACK), "5% of 99, rounded up");
		assertEquals(99, level(Skill.HITPOINTS));
		fight.ruby.runScriptlet("Combat::Magic.lower($target, Skill::ATTACK, 0.05)");
		assertEquals(94, level(Skill.ATTACK), "not lowered twice");
	}

	/**
	 * Tests Tele Block: 500 ticks, half with Protect from Magic.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testTeleBlock() throws IOException {
		fight(1);
		carry(fight.attacker, LAW, 10, CHAOS, 10, DEATH, 10);
		cast("tele_block");
		fight.ticks(2);
		long landed = fight.tick(false);
		assertEquals(landed + 500, integer("Combat::State.get($target, Combat::State::TELEBLOCKED_UNTIL)"));
		assertTrue(bool("Combat.teleblocked?($target)"));
		fight.ruby.runScriptlet("Combat::State.set($target, Combat::State::TELEBLOCKED_UNTIL, nil)");
		fight.ruby.runScriptlet("Prayer.set_bits($target, Prayer::BY_KEY[:protect_from_magic].bit)");
		fight.ruby.runScriptlet("Combat::Magic.teleblock($target, 500)");
		assertEquals(World.getWorld().getTick() + 250, integer("Combat::State.get($target, Combat::State::TELEBLOCKED_UNTIL)"));
	}

	/**
	 * Tests the Ancient spells' effects: blood heals the caster a quarter of
	 * the damage, shadow lowers Attack, and ice freezes.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testAncients() throws IOException {
		fight(1);
		fight.ruby.runScriptlet("Magic::Spellbooks.switch($attacker, :ancient)");
		carry(fight.attacker, DEATH, 100, BLOOD, 100, SOUL, 100, WATER, 100, AIR, 100);
		fight.attacker.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(13034431, 50, 99));
		cast("blood_barrage");
		fight.ticks(3);
		assertEquals(99 - 29, level(Skill.HITPOINTS));
		assertEquals(50 + 7, fight.attacker.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel(), "a quarter of 29");

		fight.ticks(2); // the next cast may come 5 ticks after the first
		cast("shadow_barrage");
		fight.ticks(3);
		assertEquals(99 - 15, level(Skill.ATTACK), "15% of 99, rounded up");

		fight.ticks(2);
		cast("ice_barrage");
		fight.ticks(3);
		assertTrue(fight.target.isMovementHeld());
		assertEquals(World.getWorld().getTick() + 32, integer("Combat::State.get($target, Combat::State::FROZEN_UNTIL)"));
	}

	// --- autocasting ------------------------------------------------------------

	/**
	 * Tests autocasting: choosing a spell on the staff's menu, attacks then
	 * casting it every 5 ticks, a stance switching back to the staff, and a
	 * new weapon forgetting the spell.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testAutocast() throws IOException {
		fight(3);
		wield(fight.attacker, WEAPON, STAFF_OF_AIR, 1);
		carry(fight.attacker, MIND, 100);
		fight.ruby.runScriptlet("Combat::Autocast.chosen($attacker, 1830)"); // wind strike
		assertTrue(bool("Combat::Autocast.active?($attacker)"));
		assertEquals("Wind Strike", string("Combat::Autocast.spell($attacker).name"));
		assertTrue(bool("Combat.combat_style_for($attacker) == Combat::Magic"));

		long first = fight.tick(true);
		assertEquals(first, fight.lastAttack());
		assertEquals(99, carried(fight.attacker, MIND));
		fight.ticks(4);
		long second = fight.tick(false);
		assertEquals(first + 5, second);
		assertEquals(second, fight.lastAttack(), "every 5 ticks");
		assertTrue(fight.fighting(), "an autocast fight goes on");

		fight.ruby.runScriptlet("Combat::Autocast.stance_chosen($attacker)");
		assertFalse(bool("Combat::Autocast.active?($attacker)"));
		assertEquals("Wind Strike", string("Combat::State.get($attacker, Combat::State::AUTOCAST_SPELL).name"),
				"the spell kept for the box");
		fight.ruby.runScriptlet("Combat::Autocast.toggle($attacker)");
		assertTrue(bool("Combat::Autocast.active?($attacker)"));

		fight.ruby.runScriptlet("Combat::Autocast.reset($attacker)");
		assertNull(string("Combat::State.get($attacker, Combat::State::AUTOCAST_SPELL)"));
		assertTrue(bool("Combat.combat_style_for($attacker) == Combat::Melee"));
	}

	/**
	 * Tests the menus a staff and spellbook open, and choosing a spell the
	 * player cannot autocast.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testAutocastMenuChoice() throws IOException {
		fight(1);
		wield(fight.attacker, WEAPON, STAFF_OF_AIR, 1);
		assertEquals(1829, integer("Combat::Autocast.menu_for($attacker)"));
		fight.ruby.runScriptlet("Combat::Autocast.chosen($attacker, 6162)"); // ice rush, on the wrong book
		assertFalse(bool("Combat::Autocast.active?($attacker)"));
		fight.attacker.getSkillSet().setSkill(Skill.MAGIC, new Skill(0, 10, 99));
		fight.ruby.runScriptlet("Combat::Autocast.chosen($attacker, 1833)"); // fire strike, level 13
		assertFalse(bool("Combat::Autocast.active?($attacker)"));

		fight.ruby.runScriptlet("Magic::Spellbooks.switch($attacker, :ancient)");
		assertEquals("You can only autocast Ancient Magicks with an Ancient staff.",
				string("Combat::Autocast.menu_for($attacker)"));
		wield(fight.attacker, WEAPON, ANCIENT_STAFF, 1);
		assertEquals(1689, integer("Combat::Autocast.menu_for($attacker)"));
		fight.ruby.runScriptlet("Magic::Spellbooks.switch($attacker, :modern)");
		wield(fight.attacker, WEAPON, SLAYERS_STAFF, 1);
		assertEquals(12050, integer("Combat::Autocast.menu_for($attacker)"));
	}

	/**
	 * Tests a spell cast from the book while autocasting: cast once, then
	 * the autocast spell again; and the fight stopping when the runes run
	 * out.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testManualCastWhileAutocasting() throws IOException {
		fight(2);
		wield(fight.attacker, WEAPON, STAFF_OF_AIR, 1);
		carry(fight.attacker, MIND, 2, FIRE, 3);
		fight.ruby.runScriptlet("Combat::Autocast.chosen($attacker, 1830)");
		fight.tick(true);
		assertEquals(1, carried(fight.attacker, MIND));
		cast("fire_strike"); // the same target: the fight goes on with it next
		fight.ticks(5);
		assertEquals(0, carried(fight.attacker, FIRE), "the fire strike");
		assertEquals(0, carried(fight.attacker, MIND));
		assertTrue(fight.fighting(), "back to autocasting");
		fight.ticks(5);
		assertFalse(fight.fighting(), "out of mind runes");
	}

	/**
	 * Tests that a special attack switched on stays on through a spell.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testSpecialKeptThroughSpell() throws IOException {
		fight(1);
		wield(fight.attacker, WEAPON, DRAGON_DAGGER, 1);
		carry(fight.attacker, AIR, 10, MIND, 10);
		fight.ruby.runScriptlet("Combat::Specials.set_active($attacker, true)");
		cast("wind_strike");
		fight.tick(false);
		assertEquals(9, carried(fight.attacker, MIND));
		assertTrue(bool("Combat::Specials.active?($attacker)"));
		assertEquals(100, integer("Combat::Specials.energy($attacker)"));
	}

	// --- spellbooks ---------------------------------------------------------------

	/**
	 * Tests praying at the Ancient altar: Ancient Magicks, then back, and
	 * an autocast spell forgotten.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testAncientAltar() throws IOException {
		fight(1);
		wield(fight.attacker, WEAPON, STAFF_OF_AIR, 1);
		fight.ruby.runScriptlet("Combat::Autocast.chosen($attacker, 1830)");
		String pray = "Prayer::Altars.pray($attacker, Struct.new(:id, :position).new(6552, $attacker.position))";
		fight.ruby.runScriptlet(pray);
		assertEquals("ancient", string("Magic::Spellbooks.book($attacker)"));
		assertNull(string("Combat::State.get($attacker, Combat::State::AUTOCAST_SPELL)"));
		fight.ruby.runScriptlet(pray);
		assertEquals("modern", string("Magic::Spellbooks.book($attacker)"));
		assertNull(fight.attacker.getAttribute("magic.spellbook"), "the modern book is the default, not saved");
	}

}
