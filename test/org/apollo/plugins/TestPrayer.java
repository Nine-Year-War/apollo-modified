package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;

import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.World;
import org.apollo.security.PlayerCredentials;
import org.jruby.embed.ScriptingContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the prayer plugin: the prayer book, switching prayers on and off,
 * drain, boosts, protection, head icons, recovery prayers, death and burying
 * bones.
 */
public class TestPrayer {

	/**
	 * The Ruby runtime holding the prayer and combat plugins.
	 */
	private static ScriptingContainer ruby;

	/**
	 * The player praying.
	 */
	private Player player;

	/**
	 * Loads the plugins.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeAll
	public static void loadScripts() throws IOException {
		ruby = CombatScripts.load();
	}

	/**
	 * Creates a player with 99 Prayer (not logged in).
	 */
	@BeforeEach
	public void createPlayer() {
		player = new Player(new PlayerCredentials("prayer", "pw", 0, 0), new Position(3222, 3222));
		setLevel(Skill.PRAYER, 99, 99);
		ruby.put("$player", player);
	}

	/**
	 * Sets a skill's current and base level.
	 * @param skill The skill.
	 * @param current The current level.
	 * @param base The base level.
	 */
	private void setLevel(int skill, int current, int base) {
		player.getSkillSet().setSkill(skill, new Skill(SkillSet.getExperienceForLevel(base), current, base));
	}

	/**
	 * Gets a skill's current level.
	 * @param skill The skill.
	 * @return The level.
	 */
	private int level(int skill) {
		return player.getSkillSet().getSkill(skill).getCurrentLevel();
	}

	/**
	 * Clicks a prayer's button.
	 * @param key The prayer's key.
	 */
	private void click(String key) {
		ruby.runScriptlet("Prayer.clicked($player, Prayer::BY_KEY.fetch(:" + key + "))");
	}

	/**
	 * Gets whether a prayer is on.
	 * @param key The prayer's key.
	 * @return {@code true} if it is.
	 */
	private boolean active(String key) {
		return Boolean.TRUE.equals(ruby.runScriptlet("Prayer.active?($player, :" + key + ")"));
	}

	/**
	 * Drains the player for some ticks.
	 * @param ticks The ticks.
	 */
	private void drain(int ticks) {
		ruby.runScriptlet(ticks + ".times { Prayer.drain($player) }");
	}

	/**
	 * Evaluates a Ruby integer expression.
	 * @param script The expression.
	 * @return The value.
	 */
	private static long integer(String script) {
		return ((Number) ruby.runScriptlet(script)).longValue();
	}

	/**
	 * Tests the prayer book against the prayer tab: eighteen prayers on
	 * buttons 5609 to 5623 and 683 to 685, lit by configs 83 to 100, at the
	 * levels the tab shows.
	 */
	@Test
	public void testBook() {
		assertEquals(18, integer("Prayer::BOOK.size"));
		assertEquals("true",
				ruby.runScriptlet("(Prayer::BOOK.map(&:button) == (5609..5623).to_a + [683, 684, 685]).to_s"));
		assertEquals("true", ruby.runScriptlet("(Prayer::BOOK.map(&:config) == (83..100).to_a).to_s"));
		assertEquals("[1, 4, 7, 10, 13, 16, 19, 22, 25, 28, 31, 34, 37, 40, 43, 46, 49, 52]",
				ruby.runScriptlet("Prayer::BOOK.map(&:level).to_s"));
	}

	/**
	 * Tests that a prayer needs its level and some points.
	 */
	@Test
	public void testRequirements() {
		setLevel(Skill.PRAYER, 42, 42);
		click("protect_from_melee");
		assertFalse(active("protect_from_melee"), "needs level 43");
		click("protect_from_missiles");
		assertTrue(active("protect_from_missiles"));

		setLevel(Skill.PRAYER, 0, 42);
		click("thick_skin");
		assertFalse(active("thick_skin"), "no points");
	}

	/**
	 * Tests that prayers of a group replace each other and other groups are
	 * left alone, and that clicking a prayer that is on switches it off.
	 */
	@Test
	public void testGroups() {
		click("thick_skin");
		click("clarity_of_thought");
		click("rock_skin");
		assertFalse(active("thick_skin"), "replaced by Rock Skin");
		assertTrue(active("rock_skin"));
		assertTrue(active("clarity_of_thought"), "another group");
		click("rock_skin");
		assertFalse(active("rock_skin"));
	}

	/**
	 * Tests the protection prayers: one at a time, each with its head icon.
	 */
	@Test
	public void testProtectionAndIcons() {
		assertEquals(Player.NO_PRAYER_ICON, player.getPrayerIcon());
		click("protect_from_melee");
		assertEquals(0, player.getPrayerIcon());
		click("protect_from_missiles");
		assertFalse(active("protect_from_melee"));
		assertEquals(1, player.getPrayerIcon());
		click("protect_from_magic");
		assertEquals(2, player.getPrayerIcon());
		click("protect_from_magic");
		assertEquals(Player.NO_PRAYER_ICON, player.getPrayerIcon());
	}

	/**
	 * Tests the drain: Thick Skin (1 a tick against a resistance of 60) takes
	 * its first point on the 61st tick; Protect from Melee (12) takes one
	 * every 5 ticks after its first 6.
	 */
	@Test
	public void testDrain() {
		click("thick_skin");
		drain(60);
		assertEquals(99, level(Skill.PRAYER));
		drain(1);
		assertEquals(98, level(Skill.PRAYER));

		click("thick_skin");
		setLevel(Skill.PRAYER, 99, 99);
		click("protect_from_melee");
		drain(30);
		assertEquals(94, level(Skill.PRAYER));
	}

	/**
	 * Tests that prayer bonus slows the drain: +5 makes the resistance 70.
	 */
	@Test
	public void testPrayerBonus() {
		ruby.runScriptlet("$old_source = Combat::Equipment.source; "
				+ "Combat::Equipment.source = Object.new.tap { |s| def s.bonuses(id) "
				+ "id == 1718 ? Combat::Bonuses.of(prayer: 5) : Combat::Bonuses::NONE end }");
		try {
			player.getEquipment().set(org.apollo.game.model.EquipmentConstants.AMULET, new Item(1718));
			assertEquals(70, integer("Prayer.resistance($player)"));
			click("thick_skin");
			drain(70);
			assertEquals(99, level(Skill.PRAYER));
			drain(1);
			assertEquals(98, level(Skill.PRAYER));
		} finally {
			ruby.runScriptlet("Combat::Equipment.source = $old_source");
		}
	}

	/**
	 * Tests running out: at 0 points every prayer goes out, with its icon.
	 */
	@Test
	public void testRunningOut() {
		setLevel(Skill.PRAYER, 1, 99);
		click("protect_from_melee");
		click("thick_skin");
		drain(4);
		assertEquals(1, level(Skill.PRAYER));
		drain(1);
		assertEquals(0, level(Skill.PRAYER));
		assertFalse(active("protect_from_melee"));
		assertFalse(active("thick_skin"));
		assertEquals(Player.NO_PRAYER_ICON, player.getPrayerIcon());
		assertEquals("false", ruby.runScriptlet("Prayer.instance_variable_get(:@praying).key?($player).to_s"),
				"off the drain list");
	}

	/**
	 * Tests the boosts: Incredible Reflexes makes 99 Attack 113 in combat.
	 */
	@Test
	public void testBoosts() {
		setLevel(Skill.ATTACK, 99, 99);
		setLevel(Skill.STRENGTH, 99, 99);
		assertEquals(99, integer("Combat.level($player, Java::OrgApolloGameModel::Skill::ATTACK)"));
		click("incredible_reflexes");
		assertEquals(113, integer("Combat.level($player, Java::OrgApolloGameModel::Skill::ATTACK)"));
		assertEquals(99, integer("Combat.level($player, Java::OrgApolloGameModel::Skill::STRENGTH)"));
	}

	/**
	 * Tests protection against another player: 40% of the hit is stopped,
	 * and only of the style protected against.
	 */
	@Test
	public void testProtection() {
		click("protect_from_melee");
		assertEquals(6, integer("Prayer.reduce_damage($player, :melee, 10)"));
		assertEquals(10, integer("Prayer.reduce_damage($player, :ranged, 10)"));
		click("protect_from_missiles");
		assertEquals(6, integer("Prayer.reduce_damage($player, :ranged, 10)"));
		assertEquals(0, integer("Prayer.reduce_damage($player, :ranged, 1)"));
	}

	/**
	 * Tests that dying puts every prayer out and none can be switched on
	 * until the respawn.
	 */
	@Test
	public void testDeath() {
		click("protect_from_melee");
		ruby.runScriptlet("Combat.kill($player, $player)");
		assertFalse(active("protect_from_melee"));
		click("thick_skin");
		assertFalse(active("thick_skin"), "dying");
		ruby.runScriptlet("Combat::State.clear_fight($player)");
	}

	/**
	 * Tests Rapid Restore and Rapid Heal: they give drained stats and
	 * Hitpoints respectively the extra turn the engine gives skills that
	 * recover rapidly, for as long as they are on.
	 */
	@Test
	public void testRapidRecovery() {
		SkillSet skills = player.getSkillSet();
		setLevel(Skill.ATTACK, 90, 99);
		setLevel(Skill.STRENGTH, 110, 99);
		setLevel(Skill.HITPOINTS, 50, 99);
		skills.normalizeRapid();
		assertEquals(90, level(Skill.ATTACK), "nothing without the prayers");

		click("rapid_restore");
		skills.normalizeRapid();
		assertEquals(91, level(Skill.ATTACK));
		assertEquals(110, level(Skill.STRENGTH), "boosts wear off at the usual rate");
		assertEquals(50, level(Skill.HITPOINTS));

		click("rapid_heal");
		skills.normalizeRapid();
		assertEquals(51, level(Skill.HITPOINTS));
		assertEquals(92, level(Skill.ATTACK), "both at once");

		click("rapid_heal");
		skills.normalizeRapid();
		assertEquals(51, level(Skill.HITPOINTS), "switched off");
		click("rapid_heal");
		ruby.runScriptlet("Prayer.deactivate_all($player)");
		skills.normalizeRapid();
		assertEquals(51, level(Skill.HITPOINTS), "all put out, as by dying");
	}

	/**
	 * Tests a drain that fails, as badly as it can: the others' prayers still
	 * drain, and the task goes on.
	 */
	@Test
	public void testFailingDrain() {
		Player other = new Player(new PlayerCredentials("devout", "pw", 0, 0), new Position(3222, 3222));
		other.getSkillSet().setSkill(Skill.PRAYER, new Skill(SkillSet.getExperienceForLevel(99), 99, 99));
		var players = World.getWorld().getPlayerRepository();
		assertTrue(players.add(player));
		assertTrue(players.add(other));
		ruby.put("$other", other);
		try {
			click("protect_from_melee");
			ruby.runScriptlet("Prayer.activate($other, Prayer::BY_KEY.fetch(:protect_from_melee)); "
					+ "class << Prayer; alias_method :drain_unbroken, :drain; "
					+ "def drain(player) = player == $player ? raise(java.lang.NoSuchMethodError.new('for this test')) : drain_unbroken(player); end; "
					+ "60.times { Prayer.drain_all }");
			assertEquals(99, level(Skill.PRAYER));
			assertTrue(other.getSkillSet().getSkill(Skill.PRAYER).getCurrentLevel() < 99);
		} finally {
			ruby.runScriptlet("class << Prayer; alias_method :drain, :drain_unbroken; end; "
					+ "Prayer.deactivate_all($player); Prayer.deactivate_all($other)");
			players.remove(player);
			players.remove(other);
		}
	}

	/**
	 * Tests Smite: a quarter of the damage dealt comes off the victim's
	 * points.
	 */
	@Test
	public void testSmite() {
		Player victim = new Player(new PlayerCredentials("smitten", "pw", 0, 0), new Position(3223, 3222));
		victim.getSkillSet().setSkill(Skill.PRAYER, new Skill(SkillSet.getExperienceForLevel(99), 99, 99));
		ruby.put("$victim", victim);
		click("smite");
		ruby.runScriptlet("Prayer.on_hit($player, $victim, 20)");
		assertEquals(94, victim.getSkillSet().getSkill(Skill.PRAYER).getCurrentLevel());
		ruby.runScriptlet("Prayer.on_hit($player, $victim, 3)");
		assertEquals(94, victim.getSkillSet().getSkill(Skill.PRAYER).getCurrentLevel(), "under 4 drains nothing");
	}

	/**
	 * Tests Redemption: a hit leaving the player alive under a tenth of their
	 * Hitpoints heals a quarter of their Prayer level and uses every point.
	 */
	@Test
	public void testRedemption() {
		setLevel(Skill.HITPOINTS, 10, 99);
		click("redemption");
		ruby.runScriptlet("Prayer.on_hit($player, $player, 1)");
		assertEquals(10, level(Skill.HITPOINTS), "9.9 is the line");
		assertTrue(active("redemption"));

		setLevel(Skill.HITPOINTS, 9, 99);
		ruby.runScriptlet("Prayer.on_hit($player, $player, 0)");
		assertEquals(9, level(Skill.HITPOINTS), "a hit of 0 does not count");
		ruby.runScriptlet("Prayer.on_hit($player, $player, 1)");
		assertEquals(9 + 24, level(Skill.HITPOINTS));
		assertEquals(0, level(Skill.PRAYER));
		assertFalse(active("redemption"));
		assertEquals(5, integer("Prayer::BY_KEY[:redemption].icon"));
	}

	/**
	 * Tests Retribution: on death it hits a killer standing next to the
	 * dying player for up to a quarter of their Prayer level, and not one
	 * further away.
	 */
	@Test
	public void testRetribution() {
		Player killer = new Player(new PlayerCredentials("killer", "pw", 0, 0), new Position(3223, 3223));
		killer.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.getExperienceForLevel(99), 99, 99));
		var repository = org.apollo.game.model.World.getWorld().getPlayerRepository();
		assertTrue(repository.add(player) && repository.add(killer));
		ruby.put("$killer", killer);
		ruby.runScriptlet("Combat.define_singleton_method(:rand) { |range| range.max }");
		try {
			click("retribution");
			ruby.runScriptlet("Combat.kill($player, $killer)");
			assertEquals(99 - 24, killer.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel(), "diagonally next to it");
			assertFalse(active("retribution"));

			ruby.runScriptlet("Combat::State.clear_fight($player)");
			killer.setPosition(new Position(3224, 3224));
			click("retribution");
			ruby.runScriptlet("Combat.kill($player, $killer)");
			assertEquals(99 - 24, killer.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel(), "too far");
		} finally {
			ruby.runScriptlet("Combat.singleton_class.remove_method(:rand); Combat::State.clear_fight($player)");
			repository.remove(player);
			repository.remove(killer);
		}
	}

	/**
	 * Tests burying bones: the bones go, the experience comes, and the next
	 * bones must wait two ticks.
	 */
	@Test
	public void testBurying() {
		player.getInventory().set(0, new Item(526));
		player.getInventory().set(1, new Item(536));
		ruby.runScriptlet("Prayer::Bones.bury($player, 0, 526)");
		assertNull(player.getInventory().get(0));
		assertEquals(4.5, player.getSkillSet().getSkill(Skill.PRAYER).getExperience()
				- SkillSet.getExperienceForLevel(99), 1e-9);
		ruby.runScriptlet("Prayer::Bones.bury($player, 1, 536)");
		assertNotNull(player.getInventory().get(1), "too soon after the last");
		ruby.runScriptlet("Prayer::Bones.bury($player, 1, 526)");
		assertNotNull(player.getInventory().get(1), "not the item in that slot");
	}

}
