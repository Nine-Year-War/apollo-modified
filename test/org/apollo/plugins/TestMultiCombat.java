package org.apollo.plugins;

import static org.apollo.plugins.CombatHarness.messages;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.apollo.game.event.Event;
import org.apollo.game.event.impl.MultiCombatEvent;
import org.apollo.game.event.impl.OpenOverlayEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.World;
import org.apollo.game.model.area.AreaMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Tests where fights are multi-way and what that changes: who may attack
 * whom, bursts and barrages catching a crowd, Retribution, arenas and safe
 * spots, and what the client shows. The fights are in the Wilderness, on its
 * own rules (not player combat everywhere).
 */
public class TestMultiCombat {

	/**
	 * A tile in the Wilderness's multi-way north-east (level 43), and one in
	 * the single-way part, at the same level.
	 */
	private static final Position MULTI = new Position(3230, 3860), SINGLE = new Position(3190, 3850);

	/**
	 * Ruby: a stand-in for Random whose rolls always hit for the most.
	 */
	private static final String ALWAYS_HITS = "Object.new.tap { |r| def r.rand(range = nil) = range ? range.max : 0.0 }";

	/**
	 * The fight: the attacker a few tiles west of the target.
	 */
	private CombatHarness fight;

	/**
	 * Areas a test added.
	 */
	private final List<String> areas = new ArrayList<>();

	/**
	 * Starts a fight in the Wilderness, everyone at level 99 and the attacker
	 * on the Ancient spellbook with plenty of runes.
	 * @param at Where the target stands.
	 * @throws IOException if a script cannot be read.
	 */
	private void fightAt(Position at) throws IOException {
		World.getWorld().getRegionRepository().createSquare(at.getX() >> 6, at.getY() >> 6);
		fight = new CombatHarness(new Position(at.getX() - 4, at.getY()), at);
		fight.ruby.runScriptlet("Combat.pvp_everywhere = false; Combat::Magic.random = " + ALWAYS_HITS);
		ready(fight.attacker);
		ready(fight.target);
		fight.ruby.runScriptlet("Magic::Spellbooks.switch($attacker, :ancient); "
				+ "[555, 560, 565, 562, 554, 556].each_with_index { |rune, slot| $attacker.inventory.set(slot, Java::OrgApolloGameModel::Item.new(rune, 1000)) }");
		fight.see();
	}

	/**
	 * Gives a player level 99 in everything.
	 * @param player The player.
	 */
	private static void ready(Player player) {
		for (int skill = 0; skill < player.getSkillSet().size(); skill++) {
			player.getSkillSet().setSkill(skill, new Skill(13034431, 99, 99));
		}
	}

	/**
	 * Has another player join at an offset from the target.
	 * @param name Their name.
	 * @param x How far east.
	 * @param y How far north.
	 * @return The player.
	 */
	private Player join(String name, int x, int y) {
		Position target = fight.target.getPosition();
		Player player = fight.join(name, new Position(target.getX() + x, target.getY() + y, target.getHeight()));
		ready(player);
		return player;
	}

	/**
	 * Puts everything back.
	 */
	@AfterEach
	public void end() {
		if (fight != null) {
			fight.ruby.runScriptlet("Combat.pvp_everywhere = true; Combat::Magic.random = Random; Combat::Poison.random = Random; "
					+ "Magic::Spellbooks.switch($attacker, :modern)");
			fight.close();
		}
		AreaMap map = World.getWorld().getAreaMap();
		areas.forEach(name -> map.remove(map.find(name)));
		areas.clear();
	}

	/**
	 * Defines an area for a test: a square round a tile.
	 * @param name Its name.
	 * @param centre The tile.
	 * @param properties Its properties, in Ruby.
	 */
	private void area(String name, Position centre, String properties) {
		areas.add(name);
		fight.ruby.runScriptlet("Areas.define(:" + name + ", [[" + (centre.getX() - 3) + ", " + (centre.getY() - 3) + ", "
				+ (centre.getX() + 3) + ", " + (centre.getY() + 3) + "]], " + properties + ")");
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
	 * Casts a spell at the target and waits for it to land.
	 * @param spell The spell's key.
	 */
	private void cast(String spell) {
		ruby("Combat.start($attacker, $target, Magic::Spells.find(:" + spell + "))");
		fight.ticks(6);
	}

	/**
	 * Gets a player's hitpoints.
	 * @param player The player.
	 * @return The current level.
	 */
	private static int hitpoints(Player player) {
		return player.getSkillSet().getSkill(Skill.HITPOINTS).getCurrentLevel();
	}

	/**
	 * Tests the Wilderness's levels, above ground and below, and its
	 * boundaries.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testLevels() throws IOException {
		fightAt(MULTI);
		int[][] levels = { { 3100, 3519, 0 }, { 3100, 3520, 1 }, { 3100, 3528, 2 }, { 3100, 3967, 56 }, { 3100, 3968, 0 },
			{ 2943, 3600, 0 }, { 2944, 3600, 11 }, { 3391, 3600, 11 }, { 3392, 3600, 0 }, { 3222, 3218, 0 },
			{ 3086, 9932, 2 }, { 3100, 9919, 0 }, { 3100, 9920, 1 }, { 3100, 10367, 56 }, { 3100, 10368, 0 } };
		for (int[] level : levels) {
			assertEquals((long) level[2], ruby("Wilderness.level(Position.new(" + level[0] + ", " + level[1] + ", 0))"),
					level[0] + ", " + level[1]);
		}
	}

	/**
	 * Tests that every multi-way zone lies in the Wilderness and on the 8 by 8
	 * tile zones the game marks them by, and some tiles either side of them.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testZones() throws IOException {
		fightAt(MULTI);
		@SuppressWarnings("unchecked")
		List<List<Object>> zones = (List<List<Object>>) ruby("Wilderness::MULTI_COMBAT");
		assertEquals(8, zones.size());
		for (List<Object> zone : zones) {
			long[] bounds = zone.stream().mapToLong(n -> ((Number) n).longValue()).toArray();
			assertTrue(bounds[0] % 8 == 0 && bounds[1] % 8 == 0 && bounds[2] % 8 == 7 && bounds[3] % 8 == 7, zone.toString());
			assertTrue(bounds[0] >= 2944 && bounds[1] >= 3520 && bounds[2] <= 3391 && bounds[3] <= 3967, zone.toString());
		}
		int[][] multi = { { 3230, 3525 }, { 3288, 3886 }, { 3030, 3630 }, { 3100, 3880 }, { 3240, 3750 } };
		int[][] single = { { 3100, 3525 }, { 3190, 3850 }, { 3222, 3218 }, { 3105, 3935 }, { 3086, 9932 }, { 3230, 3519 } };
		for (int[] tile : multi) {
			assertTrue(is("Areas.multi?(Position.new(" + tile[0] + ", " + tile[1] + ", 0))"), tile[0] + ", " + tile[1]);
		}
		for (int[] tile : single) {
			assertFalse(is("Areas.multi?(Position.new(" + tile[0] + ", " + tile[1] + ", 0))"), tile[0] + ", " + tile[1]);
		}
	}

	/**
	 * Tests a third player joining a fight: refused in single-way combat,
	 * let in where it is multi-way.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testThirdPlayer() throws IOException {
		for (Position at : List.of(SINGLE, MULTI)) {
			fightAt(at);
			Player third = join("third", 1, 0);
			ruby("Combat.start($attacker, $target, Magic::Spells.find(:ice_rush))");
			fight.tick(false);
			messages(third);
			ruby("Combat.start($third, $target)");
			boolean multi = at == MULTI;
			assertEquals(multi, third.getAction() != null);
			assertEquals(multi ? List.of() : List.of("Someone else is fighting that player."), messages(third));
			end();
			fight = null;
		}
	}

	/**
	 * Tests a fight of two on one that leaves a multi-way area: only whoever
	 * hit last may go on. The other's next attack is refused, though its fight
	 * began where it was allowed.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testLeavingMultiCombat() throws IOException {
		fightAt(MULTI);
		Player third = join("third", 1, 0);
		fight.attacker.setPosition(new Position(MULTI.getX() - 1, MULTI.getY()));
		ruby("Combat.start($attacker, $target); Combat.start($third, $target)");
		fight.tick(false);
		assertTrue(fight.attacker.getAction() != null && third.getAction() != null, "both fight one");

		// the same fight, a moment later, on single-way ground
		World.getWorld().getRegionRepository().createSquare(SINGLE.getX() >> 6, SINGLE.getY() >> 6);
		fight.target.setPosition(SINGLE);
		fight.attacker.setPosition(new Position(SINGLE.getX() - 1, SINGLE.getY()));
		third.setPosition(new Position(SINGLE.getX() + 1, SINGLE.getY()));
		messages(fight.attacker);
		messages(third);
		fight.ticks(8);
		assertEquals(1, List.of(fight.attacker, third).stream().map(Player::getAction).filter(Objects::nonNull).count());
		List<String> refused = new ArrayList<>(messages(fight.attacker));
		refused.addAll(messages(third));
		assertEquals(List.of("Someone else is fighting that player."), refused);
	}

	/**
	 * Tests Ice Barrage on a crowd: the target and those round it are frozen
	 * and hurt, nine in all; the caster, who is one of those round it, and
	 * anyone further off are not. It costs one spell's runes, and skulls the
	 * caster.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testBarrage() throws IOException {
		fightAt(MULTI);
		fight.attacker.setPosition(new Position(MULTI.getX() - 1, MULTI.getY()));
		List<Player> crowd = new ArrayList<>();
		for (int i = 0; i < 12; i++) { // more than it can hit, some on the same tile
			crowd.add(join("crowd" + i, i % 3 - 1, i < 6 ? 1 : -1));
		}
		Player far = join("far", 2, 0), upstairs = join("upstairs", 0, 0);
		upstairs.setPosition(new Position(MULTI.getX(), MULTI.getY(), 1));
		double before = fight.attacker.getSkillSet().getSkill(Skill.MAGIC).getExperience();

		ruby("Combat.start($attacker, $target, Magic::Spells.find(:ice_barrage))");
		fight.ticks(4);

		assertTrue(is("Combat::Magic.frozen?($target)"));
		assertEquals(69, hitpoints(fight.target));
		long hurt = crowd.stream().filter(player -> hitpoints(player) == 69).count();
		assertEquals(8, hurt, "nine with the target");
		for (int i = 0; i < 12; i++) {
			assertEquals(hitpoints(crowd.get(i)) == 69, is("Combat::Magic.frozen?($crowd" + i + ")"));
			assertEquals(hitpoints(crowd.get(i)) == 69, crowd.get(i).isMovementHeld());
		}
		for (Player missed : List.of(fight.attacker, far, upstairs)) {
			assertEquals(99, hitpoints(missed));
			assertFalse(missed.isMovementHeld());
		}
		assertEquals(994, fight.attacker.getInventory().getAmount(555), "6 water runes, once");
		assertEquals(996, fight.attacker.getInventory().getAmount(560));
		double gained = fight.attacker.getSkillSet().getSkill(Skill.MAGIC).getExperience() - before;
		assertEquals(52 + 9 * 30 * 2.0, gained, 0.01, "the cast once, and all the damage");
		assertTrue(fight.attacker.isSkulled());
	}

	/**
	 * Tests that a barrage in single-way combat, and a spell that is not a
	 * burst or barrage anywhere, hit only the target.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testOneTarget() throws IOException {
		fightAt(SINGLE);
		Player near = join("near", 0, 1);
		cast("ice_barrage");
		assertEquals(69, hitpoints(fight.target));
		assertEquals(99, hitpoints(near));
		end();

		fightAt(MULTI);
		near = join("near", 0, 1);
		cast("ice_blitz");
		assertEquals(73, hitpoints(fight.target));
		assertEquals(99, hitpoints(near));
	}

	/**
	 * Tests a target just outside a multi-way area: a barrage does not spill
	 * over the line into it.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testAcrossTheLine() throws IOException {
		World.getWorld().getRegionRepository().createSquare(50, 60);
		fightAt(new Position(3199, 3850));
		Player inside = join("inside", 1, 0);
		assertTrue(is("Areas.multi?($inside.position) and not Areas.multi?($target.position)"));
		cast("ice_barrage");
		assertEquals(69, hitpoints(fight.target));
		assertEquals(99, hitpoints(inside));
	}

	/**
	 * Tests who a barrage leaves out of the crowd: those outside the
	 * multi-way area, those the caster may not attack, and the dying.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testLeftOut() throws IOException {
		// at the zone's western edge: a tile further west is single-way
		Position edge = new Position(3200, 3850);
		World.getWorld().getRegionRepository().createSquare(49, 60);
		fightAt(edge);
		fight.attacker.setPosition(new Position(3204, 3850));
		Player outside = join("outside", -1, 0), weak = join("weak", 0, 1), dying = join("dying", 1, 1), fair = join("fair", 1, 0);
		for (int skill = 0; skill < weak.getSkillSet().size(); skill++) {
			weak.getSkillSet().setSkill(skill, new Skill(1154, 10, 10)); // too low a level for a level 43 Wilderness fight
		}
		ruby("Combat::State.set($dying, Combat::State::DYING, true)");
		cast("ice_barrage");
		assertEquals(69, hitpoints(fight.target));
		assertEquals(69, hitpoints(fair));
		assertEquals(99, hitpoints(outside));
		assertEquals(10, hitpoints(weak));
		assertEquals(99, hitpoints(dying));
	}

	/**
	 * Tests Blood Barrage healing its caster by a share of what it does to
	 * everyone, and Shadow Barrage lowering everyone's Attack.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testEffects() throws IOException {
		fightAt(MULTI);
		Player near = join("near", 0, 1);
		ruby("$attacker.inventory.set(6, Java::OrgApolloGameModel::Item.new(566, 1000)); Combat::Specials.set_level($attacker, 3, 10)");
		cast("blood_barrage");
		assertEquals(70, hitpoints(near));
		assertEquals(10 + 2 * (29 / 4), hitpoints(fight.attacker));
		cast("shadow_barrage");
		for (Player hit : List.of(near, fight.target)) {
			assertEquals(84, hit.getSkillSet().getSkill(Skill.ATTACK).getCurrentLevel());
		}
	}

	/**
	 * Tests Retribution: in multi-way combat it hits everyone next to the one
	 * who died, in single-way only their killer, and never someone further
	 * off. One it kills strikes back in turn.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testRetribution() throws IOException {
		for (Position at : List.of(MULTI, SINGLE)) {
			fightAt(at);
			fight.attacker.setPosition(new Position(at.getX() - 1, at.getY()));
			Player near = join("near", 0, 1), next = join("next", 0, 2), far = join("far", 2, 0);
			ruby("module Combat; def self.rand(*) = 20; end; "
					+ "[$target, $near].each { |p| Prayer.activate(p, Prayer::BOOK.find { |b| b.key == :retribution }) }; "
					+ "Combat::Specials.set_level($near, 3, 15)");
			try {
				ruby("Combat.kill($target, $attacker)");
			} finally {
				ruby("class << Combat; remove_method :rand; end");
			}
			boolean multi = at == MULTI;
			assertEquals(multi, near.isDead());
			assertEquals(multi ? 79 : 99, hitpoints(next), "only the second's Retribution reaches them");
			assertEquals(multi ? 59 : 79, hitpoints(fight.attacker), "next to both");
			assertEquals(99, hitpoints(far));
			end();
			fight = null;
		}
	}

	/**
	 * Tests an arena: anyone may fight there, outside the Wilderness and
	 * whatever their levels, nobody is skulled for it, and not across its
	 * edge. A single-way arena stays so in a multi-way area.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testArena() throws IOException {
		Position lumbridge = new Position(3222, 3222);
		fightAt(lumbridge);
		fight.target.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(1154, 50, 10));
		ruby("Combat.start($attacker, $target)");
		assertNull(fight.attacker.getAction(), "not in the Wilderness");

		area("arena", lumbridge, "pvp: true");
		fight.attacker.setPosition(new Position(3221, 3222));
		ruby("Combat.start($attacker, $target)");
		fight.tick(false);
		assertNotNull(fight.attacker.getAction());
		assertFalse(fight.attacker.isSkulled());
		assertFalse(is("Combat::Rules.refusal($attacker, $target)"));

		fight.attacker.setPosition(new Position(3218, 3222));
		assertNotNull(ruby("Combat::Rules.refusal($attacker, $target)"), "from outside");
		end();

		fightAt(MULTI);
		area("duel", MULTI, "multi: false");
		assertFalse(is("Areas.multi?($target.position)"));
		Player near = join("near", 0, 1);
		cast("ice_barrage");
		assertEquals(99, hitpoints(near));
	}

	/**
	 * Tests a safe spot: nobody fights in, into or out of it, even with
	 * player combat allowed everywhere.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testSafeSpot() throws IOException {
		fightAt(MULTI);
		area("lobby", MULTI, "pvp: false");
		ruby("Combat.pvp_everywhere = true");
		assertEquals("You can't fight here.", ruby("Combat::Rules.refusal($attacker, $target)"));
		assertEquals("You can't fight here.", ruby("Combat::Rules.refusal($target, $attacker)"));
	}

	/**
	 * Tests what the client is told: the crossed swords and the level overlay
	 * as its player comes and goes, each only when it changes.
	 * @throws IOException if a script cannot be read.
	 */
	@Test
	public void testDisplay() throws IOException {
		fightAt(MULTI);
		Player player = fight.target;
		player.setPosition(new Position(3222, 3218));
		CombatHarness.sent(player);
		ruby("Areas::Display.update($target)"); // logging in
		assertEquals(List.of("single", "overlay -1"), shown(player));

		assertEquals(List.of("overlay 193"), walkTo(player, 3190, 3850));
		assertEquals(List.of(), walkTo(player, 3191, 3850));
		assertEquals(List.of("multi"), walkTo(player, 3200, 3850));
		assertEquals(List.of(), walkTo(player, 3201, 3880));
		assertEquals(List.of("single", "overlay 197"), walkTo(player, 3086, 9932));
		assertEquals(List.of("overlay -1"), walkTo(player, 3222, 3218));
	}

	/**
	 * Moves a player and ends the tick.
	 * @param player The player.
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 * @return What their client was told.
	 */
	private static List<String> walkTo(Player player, int x, int y) {
		player.setPosition(new Position(x, y));
		World.getWorld().getAreaMap().update(List.of(player));
		return shown(player);
	}

	/**
	 * Takes what a client has been told about where its player is.
	 * @param player The player.
	 * @return What it was told.
	 */
	private static List<String> shown(Player player) {
		List<String> shown = new ArrayList<>();
		for (Event event : CombatHarness.sent(player)) {
			if (event instanceof MultiCombatEvent multi) {
				shown.add(multi.isMultiCombat() ? "multi" : "single");
			} else if (event instanceof OpenOverlayEvent overlay) {
				shown.add("overlay " + overlay.getInterfaceId());
			}
		}
		return shown;
	}

}
