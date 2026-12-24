package org.apollo.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.apollo.game.GameConstants;
import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.World;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.def.UntradeableItems;
import org.apollo.game.model.region.CollisionMap;
import org.apollo.game.model.region.GroundItem;
import org.apollo.game.model.region.GroundItems;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests skulls and what dying costs: who is skulled and for how long, which
 * items are kept, whose the rest are, and that none is ever made or lost.
 */
public class TestDeath {

	/**
	 * Item ids, worth more the later they come: bones and coins are worth
	 * nothing, and arrows and coins stack.
	 */
	private static final int BONES = 526, COINS = 995, ARROW = 892, SWORD = 1277, SHIELD = 1201, BODY = 1127, WHIP = 4151,
			CAPE = 6570;

	/**
	 * The ticks from the killing blow to the respawn.
	 */
	private static final int DEATH_TICKS = 5;

	/**
	 * Where the victim stands.
	 */
	private static final Position HERE = new Position(3223, 3222);

	/**
	 * The two players.
	 */
	private CombatHarness fight;

	/**
	 * The players, for brevity.
	 */
	private Player attacker, target;

	/**
	 * The ground items.
	 */
	private final GroundItems ground = World.getWorld().getGroundItems();

	/**
	 * Puts two players next to each other in Lumbridge.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeEach
	public void start() throws IOException {
		ItemDefinition[] definitions = new ItemDefinition[8000];
		for (int id = 0; id < definitions.length; id++) {
			definitions[id] = new ItemDefinition(id);
		}
		definitions[COINS].setStackable(true);
		definitions[ARROW].setStackable(true);
		int[] byValue = { ARROW, SWORD, SHIELD, BODY, WHIP, CAPE };
		for (int i = 0; i < byValue.length; i++) {
			definitions[byValue[i]].setValue(100 * (i + 1));
		}
		ItemDefinition.init(definitions);
		UntradeableItems.load(new StringReader(CAPE + "\tFire cape\n"));

		fight = new CombatHarness(new Position(3222, 3222), HERE);
		attacker = fight.attacker;
		target = fight.target;
		World.getWorld().getRegionRepository().createSquare(50, 50);
		fight.ruby.runScriptlet("[$attacker, $target].each { |p| p.skill_set.set_skill(Skill::HITPOINTS, "
				+ "Skill.new(13034431, 99, 99)); p.skill_set.set_skill(Skill::PRAYER, Skill.new(13034431, 99, 99)) }");
	}

	/**
	 * Takes the players away and clears the map.
	 */
	@AfterEach
	public void end() {
		fight.close();
		UntradeableItems.clear();
	}

	/**
	 * Runs a script and gets whether it was true.
	 * @param script The script.
	 * @return The answer.
	 */
	private boolean is(String script) {
		return Boolean.TRUE.equals(fight.ruby.runScriptlet(script));
	}

	/**
	 * Has the attacker kill the target, and runs the game to the respawn.
	 */
	private void die() {
		fight.ruby.runScriptlet("Combat.kill($target, $attacker)");
		fight.ticks(DEATH_TICKS);
	}

	/**
	 * Adds up items by id.
	 * @param inventories The inventories they are in.
	 * @return The amount of each.
	 */
	private static Map<Integer, Long> count(Inventory... inventories) {
		Map<Integer, Long> amounts = new TreeMap<>();
		for (Inventory inventory : inventories) {
			for (Item item : inventory.getItems()) {
				if (item != null) {
					amounts.merge(item.getId(), (long) item.getAmount(), Long::sum);
				}
			}
		}
		return amounts;
	}

	/**
	 * Adds up the items on a tile that belong to a player.
	 * @param owner The player.
	 * @param position The tile.
	 * @return The amount of each.
	 */
	private Map<Integer, Long> lying(Player owner, Position position) {
		Map<Integer, Long> amounts = new TreeMap<>();
		for (GroundItem item : ground.getItems(position)) {
			if (item.getOwner() == owner.getEncodedName()) {
				assertFalse(item.isPublic(), "theirs alone at first");
				amounts.merge(item.getId(), (long) item.getAmount(), Long::sum);
			}
		}
		return amounts;
	}

	/**
	 * Gives the target a full set: a whip and a shield in hand, and a body, a
	 * sword, 50 arrows and 1000 coins in the inventory.
	 */
	private void outfit() {
		target.getEquipment().set(EquipmentConstants.WEAPON, new Item(WHIP));
		target.getEquipment().set(EquipmentConstants.SHIELD, new Item(SHIELD));
		target.getInventory().add(SWORD, 1);
		target.getInventory().add(ARROW, 50);
		target.getInventory().add(BODY, 1);
		target.getInventory().add(COINS, 1000);
	}

	/**
	 * Tests who is skulled: whoever attacks first, and not those who fight
	 * back, even once the fight or the skull is over.
	 */
	@Test
	public void testTheAggressorIsSkulled() {
		assertFalse(attacker.isSkulled());
		fight.tick(true);
		assertTrue(attacker.isSkulled());
		assertFalse(target.isSkulled());

		fight.ruby.runScriptlet("Combat::Skulls.attacked($target, $attacker)");
		assertFalse(target.isSkulled(), "fighting back");
		fight.ruby.runScriptlet("Combat::Skulls.unskull($attacker); Combat::Skulls.attacked($target, $attacker)");
		assertFalse(target.isSkulled(), "still fighting back");
		assertFalse(attacker.isSkulled());
		fight.ruby.runScriptlet("Combat::Skulls.attacked($attacker, $target)");
		assertTrue(attacker.isSkulled(), "still the aggressor");
	}

	/**
	 * Tests how long a skull lasts, that a new victim starts it again and the
	 * same fight does not, and that attacks are forgotten.
	 */
	@Test
	public void testSkullsRunOut() {
		fight.ruby.runScriptlet("Combat::Skulls.attacked($attacker, $target); Combat::Skulls.count_down(1990)");
		assertEquals(10, ((Number) attacker.getAttribute("combat.skull_ticks_left")).intValue());
		fight.ruby.runScriptlet("Combat::Skulls.attacked($attacker, $target)");
		assertEquals(10, ((Number) attacker.getAttribute("combat.skull_ticks_left")).intValue(), "the same fight");
		fight.ruby.put("$other", new Player(new PlayerCredentials("other", "pw", 0, 0), HERE));
		fight.ruby.runScriptlet("Combat::Skulls.attacked($attacker, $other)");
		assertEquals(2000, ((Number) attacker.getAttribute("combat.skull_ticks_left")).intValue(), "someone new");

		fight.ruby.runScriptlet("Combat::Skulls.count_down(1990); Combat::Skulls.count_down(10)");
		assertFalse(attacker.isSkulled());
		assertNull(attacker.getAttribute("combat.skull_ticks_left"));

		fight.ruby.runScriptlet("Combat::Skulls.forget_old_attacks");
		assertTrue(is("Combat::Skulls.counts == [0, 1]"));
		World.getWorld().getRegionRepository().clear();
		fight.ticks(2000);
		assertTrue(is("Combat::Skulls.attacked($target, $attacker); $target.skulled?"), "20 minutes after the last attack");
		fight.ruby.runScriptlet("Combat::Skulls.forget_old_attacks");
		assertTrue(is("Combat::Skulls.counts == [1, 1]"), "only the target's attack is left");
	}

	/**
	 * Tests that a player comes back with the skull they left with, and that
	 * logging out does not turn the player attacked into the aggressor.
	 */
	@Test
	public void testSkullsOutliveALogout() {
		fight.ruby.runScriptlet("Combat::Skulls.attacked($attacker, $target); Combat::Skulls.count_down(500)");
		Player again = new Player(new PlayerCredentials("harness1", "pw", 0, 0), HERE);
		again.setAttribute("combat.skull_ticks_left", 1500); // as the save has it
		fight.ruby.put("$again", again);
		fight.ruby.runScriptlet("Combat::Skulls.resume($again); Combat::Skulls.attacked($target, $again)");
		assertTrue(again.isSkulled());
		assertFalse(target.isSkulled());
		fight.ruby.runScriptlet("Combat::Skulls.resume($target)");
		assertFalse(target.isSkulled(), "they left without one");
	}

	/**
	 * Tests an ordinary death: the three most valuable items are kept, in the
	 * inventory, and the rest lands as the player respawns, the killer's.
	 */
	@Test
	public void testKeepingThree() {
		outfit();
		fight.ruby.runScriptlet("Combat.kill($target, $attacker)");
		fight.ticks(DEATH_TICKS - 1);
		assertEquals(0, ground.size(), "not before the respawn");
		assertFalse(target.takeSaveRequest());
		fight.tick(false);

		assertEquals(Map.of(WHIP, 1L, BODY, 1L, SHIELD, 1L), count(target.getInventory()));
		assertEquals(0, target.getEquipment().size());
		assertEquals(Map.of(BONES, 1L, SWORD, 1L, ARROW, 50L, COINS, 1000L), lying(attacker, HERE));
		assertEquals(4, ground.size());
		assertEquals(GameConstants.HOME, target.getPosition());
		assertFalse(target.isDead());
		assertTrue(target.takeSaveRequest(), "saved before anyone else can have them");

		fight.ticks(DEATH_TICKS * 2);
		assertEquals(4, ground.size(), "once");
		assertEquals(3, target.getInventory().size());
	}

	/**
	 * Tests that a skull costs everything, and that dying takes it away.
	 */
	@Test
	public void testSkulledKeepsNothing() {
		outfit();
		fight.ruby.runScriptlet("Combat::Skulls.attacked($target, $attacker)");
		assertTrue(target.isSkulled());
		die();
		assertEquals(0, target.getInventory().size() + target.getEquipment().size());
		assertEquals(Map.of(BONES, 1L, SWORD, 1L, SHIELD, 1L, BODY, 1L, WHIP, 1L, ARROW, 50L, COINS, 1000L), lying(attacker, HERE));
		assertFalse(target.isSkulled());
		assertTrue(is("Combat::Skulls.counts == [0, 0]"));
	}

	/**
	 * Tests Protect Item: one more, with a skull or without, as it was when
	 * the blow fell; and that a stack is kept one at a time.
	 */
	@Test
	public void testProtectItem() {
		outfit();
		fight.ruby.runScriptlet("$protect = Prayer::BOOK.find { |p| p.key == :protect_item }; Prayer.activate($target, $protect)");
		die();
		assertEquals(Map.of(WHIP, 1L, BODY, 1L, SHIELD, 1L, SWORD, 1L), count(target.getInventory()));

		target.getInventory().clear();
		target.getInventory().add(ARROW, 50);
		target.setPosition(new Position(3230, 3230));
		fight.ruby.runScriptlet("Prayer.activate($target, $protect); Combat::Skulls.attacked($target, $attacker)");
		die();
		assertEquals(Map.of(ARROW, 1L), count(target.getInventory()));
		assertEquals(Map.of(BONES, 1L, ARROW, 49L), lying(attacker, new Position(3230, 3230)));

		target.getInventory().clear();
		target.getInventory().add(ARROW, 50);
		target.setPosition(new Position(3235, 3230));
		die();
		assertEquals(Map.of(ARROW, 3L), count(target.getInventory()));
		assertEquals(Map.of(BONES, 1L, ARROW, 47L), lying(attacker, new Position(3235, 3230)));
	}

	/**
	 * Tests that an item that cannot be traded stays the dead player's, even
	 * when it is lost.
	 */
	@Test
	public void testUntradeablesAreNotTheKillers() {
		fight.ruby.runScriptlet("Combat::Skulls.skull($target)");
		target.getEquipment().set(EquipmentConstants.CAPE, new Item(CAPE));
		target.getInventory().add(WHIP, 1);
		die();
		assertEquals(Map.of(BONES, 1L, WHIP, 1L), lying(attacker, HERE));
		assertEquals(Map.of(CAPE, 1L), lying(target, HERE));
	}

	/**
	 * Tests that the kill is the player's who dealt the most damage, not the
	 * last blow's; that damage is forgotten after a minute unhurt; and that a
	 * player nobody hurt leaves their items to themselves.
	 */
	@Test
	public void testWhoGetsTheKill() {
		Player other = new Player(new PlayerCredentials("other", "pw", 0, 0), HERE);
		fight.ruby.put("$other", other);
		String hit = "style = Combat::Styles.find('accurate'); Combat.resolve_hit(%s, $target, %d, style)";
		fight.ruby.runScriptlet(String.format(hit, "$attacker", 60));
		fight.ruby.runScriptlet(String.format(hit, "$other", 39));
		assertTrue(is("Combat.dying?($target)"));
		fight.ticks(DEATH_TICKS);
		assertEquals(Map.of(BONES, 1L), lying(attacker, HERE));

		target.setPosition(HERE);
		ground.remove(ground.getItems(HERE).get(0));
		fight.ruby.runScriptlet(String.format(hit, "$attacker", 60));
		fight.ticks(100);
		fight.ruby.runScriptlet(String.format(hit, "$other", 39));
		fight.ticks(DEATH_TICKS);
		assertEquals(Map.of(BONES, 1L), lying(other, HERE), "a minute later");

		target.setPosition(HERE);
		fight.ruby.runScriptlet("Combat.kill($target, nil)");
		fight.ticks(DEATH_TICKS);
		assertEquals(Map.of(BONES, 1L), lying(target, HERE));
	}

	/**
	 * Tests that a death that goes wrong as the items land still ends in a
	 * respawn, and never gives the player back what may be on the ground.
	 */
	@Test
	public void testAFailureDoublesNothing() {
		outfit();
		fight.ruby.runScriptlet("$land = Combat::Drops.method(:land); "
				+ "Combat::Drops.define_singleton_method(:land) { |place, items| $land.call(place, items.first(2)); raise 'on purpose' }");
		try {
			die();
		} finally {
			fight.ruby.runScriptlet("Combat::Drops.define_singleton_method(:land, $land)");
		}
		assertEquals(GameConstants.HOME, target.getPosition());
		assertFalse(is("Combat.dying?($target)"));
		assertEquals(3, target.getInventory().size());
		fight.ticks(DEATH_TICKS);
		assertEquals(2, ground.size());
	}

	/**
	 * Tests a killer Retribution takes along: both die once, and each leaves
	 * their items to the other.
	 */
	@Test
	public void testBothDie() {
		attacker.getInventory().add(COINS, 7);
		target.getInventory().add(COINS, 9);
		attacker.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.getExperienceForLevel(99), 1, 99));
		fight.ruby.runScriptlet("[$attacker, $target].each { |p| Combat::Skulls.skull(p) }; module Combat; def self.rand(*) = 5; end; "
				+ "Prayer.activate($target, Prayer::BOOK.find { |p| p.key == :retribution })");
		try {
			fight.ruby.runScriptlet("Combat.kill($target, $attacker)");
		} finally {
			fight.ruby.runScriptlet("class << Combat; remove_method :rand; end");
		}
		assertTrue(is("Combat.dying?($attacker) and Combat.dying?($target)"));
		fight.ticks(DEATH_TICKS);
		assertEquals(Map.of(BONES, 1L, COINS, 9L), lying(attacker, HERE));
		assertEquals(Map.of(BONES, 1L, COINS, 7L), lying(target, new Position(3222, 3222)));
		assertEquals(4, ground.size());
	}

	/**
	 * Tests a death where the tile is full: the items land on the nearest
	 * tiles that can be walked to, and not behind a wall.
	 */
	@Test
	public void testSpilling() {
		CollisionMap collision = World.getWorld().getCollisionMap();
		Position walled = new Position(HERE.getX() - 1, HERE.getY()); // tried first
		for (int i = 0; i < GroundItems.MAX_PER_TILE - 2; i++) {
			assertNotNull(ground.drop(target, SWORD, 1, HERE));
		}
		fight.ruby.runScriptlet("Combat::Skulls.skull($target)");
		for (int i = 0; i < 28; i++) {
			target.getInventory().add(BODY, 1);
		}
		collision.blockFloor(walled.getX(), walled.getY(), 0);
		try {
			die();
		} finally {
			collision.unblockFloor(walled.getX(), walled.getY(), 0);
		}
		assertEquals(GroundItems.MAX_PER_TILE, ground.getItems(HERE).size());
		assertEquals(Map.of(BONES, 1L, BODY, 1L), lying(attacker, HERE));
		assertEquals(List.of(), ground.getItems(walled));
		assertEquals(GroundItems.MAX_PER_TILE - 2 + 29, ground.size());
		assertEquals(Map.of(BODY, 27L), lying(attacker, new Position(HERE.getX() + 1, HERE.getY())), "all together, a step away");
	}

	/**
	 * Tests many deaths with random items, skulls and prayers: everything a
	 * player had is with them or on the ground afterwards, and nothing else
	 * is, and nothing they lost is worth more than what they kept.
	 */
	@Test
	public void testNothingIsMadeOrLost() {
		Random random = new Random(1055);
		int[] ids = { COINS, ARROW, SWORD, SHIELD, BODY, WHIP, CAPE };
		for (int death = 0; death < 200; death++) {
			Position place = new Position(3210 + death % 20, 3210 + death / 20);
			target.setPosition(place);
			target.getInventory().clear();
			target.getEquipment().clear();
			for (int i = random.nextInt(29); i > 0; i--) {
				int id = ids[random.nextInt(ids.length)];
				target.getInventory().add(id, ItemDefinition.isStackable(id) ? 1 + random.nextInt(5) : 1);
			}
			for (int slot = random.nextInt(14); slot > 0; slot--) {
				target.getEquipment().set(slot, new Item(ids[1 + random.nextInt(ids.length - 1)]));
			}
			boolean skulled = random.nextBoolean(), protecting = random.nextBoolean();
			if (skulled) {
				fight.ruby.runScriptlet("Combat::Skulls.skull($target)");
			}
			if (protecting) {
				fight.ruby.runScriptlet("Prayer.activate($target, Prayer::BOOK.find { |p| p.key == :protect_item })");
			}
			Map<Integer, Long> before = count(target.getInventory(), target.getEquipment());
			long had = before.values().stream().mapToLong(Long::longValue).sum();
			die();

			Map<Integer, Long> kept = count(target.getInventory(), target.getEquipment());
			assertEquals(Math.min(had, (skulled ? 0 : 3) + (protecting ? 1 : 0)), kept.values().stream().mapToLong(Long::longValue).sum());
			Map<Integer, Long> lost = lying(attacker, place);
			assertEquals(1, lost.remove(BONES));
			lying(target, place).forEach((id, amount) -> {
				assertEquals(CAPE, id);
				lost.put(id, amount);
			});
			int cheapest = kept.keySet().stream().mapToInt(TestDeath::value).min().orElse(Integer.MAX_VALUE);
			int dearest = lost.keySet().stream().mapToInt(TestDeath::value).max().orElse(0);
			assertTrue(cheapest >= dearest, "kept " + kept + ", lost " + lost);
			lost.forEach((id, amount) -> kept.merge(id, amount, Long::sum));
			assertEquals(before, kept, "death " + death);
			for (GroundItem item : new ArrayList<>(ground.getItems(place))) {
				ground.remove(item);
			}
		}
		assertEquals(0, ground.size());
	}

	/**
	 * Gets an item's value.
	 * @param id The item.
	 * @return The value.
	 */
	private static int value(int id) {
		return ItemDefinition.forId(id).getValue();
	}

	/**
	 * Tests deaths of which one part or another goes wrong, as badly as it
	 * can: the player comes back to life all the same, and what they had is
	 * not doubled.
	 */
	@Test
	public void testAFailureLeavesNobodyDead() {
		String[][] parts = { { "Combat::Credit", "winner" }, { "Combat::Drops", "kept_count" }, { "Combat::Drops", "lose_items" },
				{ "Prayer", "retribution" }, { "Prayer", "deactivate_all" }, { "Combat", "strike_back" }, { "Combat::Hits", "forget" },
				{ "Combat::Specials", "set_energy" }, { "Combat::Specials", "set_active" }, { "Combat::Skulls", "died" } };
		for (String[] part : parts) {
			String what = part[0] + "." + part[1];
			target.teleport(HERE);
			target.getInventory().clear();
			target.getInventory().set(0, new Item(SWORD));
			fight.ruby.runScriptlet("Prayer.activate($target, Prayer::BY_KEY.fetch(:retribution)); $failed = 0; "
					+ "class << " + part[0] + "; alias_method :unbroken, :" + part[1] + "; "
					+ "def " + part[1] + "(*) = ($failed += 1; raise(java.lang.NoSuchMethodError.new('for this test'))); end");
			try {
				fight.ruby.runScriptlet("Combat.kill($target, $attacker)");
				assertTrue(is("Combat.dying?($target)"), what);
				fight.ticks(DEATH_TICKS + 1);
				assertTrue(is("$failed.positive?"), what);
			} finally {
				fight.ruby.runScriptlet("class << " + part[0] + "; alias_method :" + part[1] + ", :unbroken; remove_method :unbroken; end; "
						+ "Prayer.deactivate_all($target)");
			}
			assertFalse(is("Combat.dying?($target)"), what);
			assertTrue(is("$target.position == Combat::RESPAWN_POSITION"), what);
			long lost = ground.getItems(HERE).stream().filter(item -> item.getId() == SWORD).count();
			assertTrue(target.getInventory().getAmount(SWORD) + lost <= 1, what);
			ground.clear();
		}
	}

	/**
	 * Tests blows whose damage kills whilst everything else about them goes
	 * wrong, one thing at a time: the death starts then and there, whatever
	 * the blow was, and its killer gets the items.
	 */
	@Test
	public void testAFailureDoesNotPutOffADeath() {
		String[] blows = { "Combat.resolve_hit($attacker, $target, 99, Combat::Weapons.stance_for($attacker).style)",
				"Combat::Poison.hurt($target, 99, 'harness1')" };
		String[][] parts = { { "Combat::Credit", "add" }, { "Combat", "mark_hit" }, { "Prayer", "on_hit" }, { "Prayer", "redeem" },
				{ "Combat", "block_animation" }, { "Combat", "award_experience" }, { "Combat", "fighting?" } };
		for (String blow : blows) {
			for (String[] part : parts) {
				String what = part[0] + "." + part[1] + " in " + blow;
				target.teleport(HERE);
				target.getInventory().clear();
				target.getInventory().set(0, new Item(SWORD));
				fight.ruby.runScriptlet("Combat::Skulls.skull($target); class << " + part[0] + "; alias_method :unbroken, :" + part[1] + "; "
						+ "def " + part[1] + "(*) = raise(java.lang.NoSuchMethodError.new('for this test')); end");
				try {
					fight.ruby.runScriptlet(blow);
					assertTrue(is("$target.dead? and Combat.dying?($target)"), what);
				} finally {
					fight.ruby.runScriptlet("class << " + part[0] + "; alias_method :" + part[1] + ", :unbroken; remove_method :unbroken; end");
				}
				fight.ticks(DEATH_TICKS);
				assertFalse(is("$target.dead? or Combat.dying?($target)"), what);
				assertEquals(1L, lying(attacker, HERE).get(SWORD), what);
				World.getWorld().getRegionRepository().clear();
				World.getWorld().getRegionRepository().createSquare(50, 50);
				ground.clear();
			}
		}
	}

	/**
	 * Tests a player who is dying as they should: nothing thinks they were
	 * left dead, and has them die, and come back, once more.
	 */
	@Test
	public void testNotLeftDead() {
		fight.ruby.runScriptlet("Combat.kill($target, $attacker)");
		target.damage(99);
		for (int tick = 0; tick < DEATH_TICKS; tick++) {
			fight.ruby.runScriptlet("Combat.notice_death($target)");
			fight.tick(false);
		}
		assertTrue(is("$target.position == Combat::RESPAWN_POSITION"));
		target.teleport(HERE);
		fight.ticks(2 * DEATH_TICKS);
		assertEquals(HERE, target.getPosition());
	}

	/**
	 * Tests a player who was somehow left without Hitpoints, yet not dying,
	 * and could do nothing about it: before long they come back to life, with
	 * everything they had.
	 */
	@Test
	public void testLeftDead() {
		outfit();
		Map<Integer, Long> before = count(target.getInventory(), target.getEquipment());
		target.damage(99);
		fight.ticks(DEATH_TICKS);
		assertTrue(is("$target.dead? and not Combat.dying?($target)"), "nothing has noticed yet");

		int ticks = 0;
		while (!is("Combat.dying?($target)")) {
			assertTrue(ticks++ < 10, "noticed in time");
			fight.tick(false);
			fight.ruby.runScriptlet("Combat::Recovery.pulse");
		}
		for (int tick = 0; tick <= 10; tick++) { // and not noticed again whilst they are dying
			fight.tick(false);
			fight.ruby.runScriptlet("Combat::Recovery.pulse");
		}
		assertFalse(is("$target.dead? or Combat.dying?($target)"));
		assertTrue(is("$target.position == Combat::RESPAWN_POSITION"));
		assertEquals(before, count(target.getInventory(), target.getEquipment()));
		assertEquals(0, ground.size());
	}

}
