package org.apollo.plugins;

import static org.apollo.plugins.CombatHarness.messages;
import static org.apollo.plugins.CombatHarness.sent;
import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.fs.parser.ItemDefinitionParser;
import org.apollo.game.event.impl.SelectTabEvent;
import org.apollo.game.event.impl.TileGraphicEvent;
import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.World;
import org.apollo.game.model.area.AreaMap;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.def.UntradeableItems;
import org.apollo.game.model.region.CollisionMap;
import org.apollo.game.model.region.GroundItem;
import org.apollo.game.model.region.GroundItems;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the spells that are not cast in a fight, with the cache's own items:
 * what each uses and gives, that nothing is made or lost when one cannot be
 * finished, and what stops them. ({@link TestMagic} checks their levels and
 * runes against the client.)
 */
public class TestUtilitySpells {

	/**
	 * Runes.
	 */
	private static final int FIRE = 554, WATER = 555, AIR = 556, EARTH = 557, NATURE = 561, LAW = 563, COSMIC = 564, SOUL = 566;

	/**
	 * Other items.
	 */
	private static final int COINS = 995, WHIP = 4151, NOTED_WHIP = 4152, IRON_ORE = 440, COAL = 453, BONES = 526, BANANA = 1963;

	/**
	 * Where the caster stands.
	 */
	private static final Position HERE = new Position(3222, 3222);

	/**
	 * The cache's items.
	 */
	private static ItemDefinition[] definitions;

	/**
	 * The harness, the caster and another player.
	 */
	private CombatHarness fight;

	/**
	 * See {@link #fight}.
	 */
	private Player caster, other;

	/**
	 * Reads the items.
	 * @throws Exception if the cache cannot be read.
	 */
	@BeforeAll
	public static void load() throws Exception {
		File cache = new File("data/fs/377");
		Assumptions.assumeTrue(cache.isDirectory(), "the 377 cache is not in data/fs/377");
		try (IndexedFileSystem fs = new IndexedFileSystem(cache, true)) {
			definitions = new ItemDefinitionParser(fs).parse();
		}
	}

	/**
	 * Puts two players five tiles apart in Lumbridge, at level 99 in
	 * everything.
	 * @throws IOException if a script cannot be read.
	 */
	@BeforeEach
	public void start() throws IOException {
		ItemDefinition.init(definitions);
		UntradeableItems.load(new StringReader("6570\tFire cape\n"));
		World.getWorld().getRegionRepository().createSquare(50, 50);
		fight = new CombatHarness(HERE, new Position(3227, 3222));
		caster = fight.attacker;
		other = fight.target;
		for (Player player : List.of(caster, other)) {
			for (int skill = 0; skill < player.getSkillSet().size(); skill++) {
				player.getSkillSet().setSkill(skill, new Skill(13034431, 99, 99));
			}
			player.setLastKnownRegion(player.getPosition()); // their client's map
		}
		fight.see();
	}

	/**
	 * Puts everything back.
	 */
	@AfterEach
	public void end() {
		ruby("Magic::Teleports.random = Random; Magic::Spellbooks.switch($attacker, :modern)");
		fight.close();
		UntradeableItems.clear();
		AreaMap map = World.getWorld().getAreaMap();
		if (map.find("prison") != null) {
			map.remove(map.find("prison"));
		}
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
	 * Casts a spell, as the caster's client would ask.
	 * @param spell The spell's key.
	 * @param target What it is cast on, in Ruby: a slot, a player, or an id
	 * and position; empty for the caster.
	 */
	private void cast(String spell, String target) {
		ruby("Magic::Utility.cast($attacker, Magic::Utility.find(:" + spell + ")" + (target.isEmpty() ? "" : ", " + target) + ")");
	}

	/**
	 * Gives the caster items, each in the next slot.
	 * @param items Ids and amounts, in pairs.
	 */
	private void carry(int... items) {
		caster.getInventory().clear();
		for (int i = 0; i < items.length; i += 2) {
			caster.getInventory().set(i / 2, new Item(items[i], items[i + 1]));
		}
	}

	/**
	 * Fills the rest of the caster's inventory with whips.
	 */
	private void fill() {
		for (int slot = 0; slot < caster.getInventory().capacity(); slot++) {
			if (caster.getInventory().get(slot) == null) {
				caster.getInventory().set(slot, new Item(WHIP));
			}
		}
	}

	/**
	 * Adds up what a player carries.
	 * @param player The player.
	 * @return The amount of each item.
	 */
	private static Map<Integer, Integer> carried(Player player) {
		Map<Integer, Integer> amounts = new TreeMap<>();
		for (Item item : player.getInventory().getItems()) {
			if (item != null) {
				amounts.merge(item.getId(), item.getAmount(), Integer::sum);
			}
		}
		return amounts;
	}

	/**
	 * Gets the caster's experience in a skill.
	 * @param skill The skill.
	 * @return The experience.
	 */
	private double experience(int skill) {
		return caster.getSkillSet().getSkill(skill).getExperience();
	}

	// --- alchemy ------------------------------------------------------------

	/**
	 * Tests both alchemies: two fifths and three fifths of an item's value,
	 * one of a stack (noted ones too), the experience, the wait between
	 * casts and the spellbook shown again.
	 */
	@Test
	public void testAlchemy() {
		int value = ItemDefinition.forId(WHIP).getValue();
		assertTrue(value > 0);
		carry(FIRE, 100, NATURE, 10, NOTED_WHIP, 5);
		double before = experience(Skill.MAGIC);
		sent(caster);
		cast("low_alchemy", "2");
		assertEquals(new TreeMap<>(Map.of(FIRE, 97, NATURE, 9, NOTED_WHIP, 4, COINS, value * 2 / 5)), carried(caster));
		assertEquals(31, experience(Skill.MAGIC) - before, 0.001);
		assertTrue(sent(caster).stream().anyMatch(event -> event instanceof SelectTabEvent tab && tab.getTab() == 6));

		cast("low_alchemy", "2");
		assertEquals(4, carried(caster).get(NOTED_WHIP), "too soon");
		fight.ticks(3);
		cast("high_alchemy", "2");
		assertEquals(3, carried(caster).get(NOTED_WHIP));
		assertEquals(value * 2 / 5 + value * 3 / 5, carried(caster).get(COINS));
		fight.ticks(4);
		cast("high_alchemy", "2");
		assertEquals(3, carried(caster).get(NOTED_WHIP), "still too soon");
	}

	/**
	 * Tests alchemy on the last rune of its own cost: it cannot pay for the
	 * spell and be turned into coins as well.
	 */
	@Test
	public void testAlchemyOnItsOwnRunes() {
		for (int slot = 0; slot < 2; slot++) {
			carry(FIRE, 5, NATURE, 1);
			Map<Integer, Integer> before = carried(caster);
			cast("high_alchemy", String.valueOf(slot));
			assertEquals(before, carried(caster));
			fight.ticks(5);
		}
		carry(FIRE, 5, NATURE, 2);
		cast("high_alchemy", "1");
		assertEquals(Map.of(COINS, ItemDefinition.forId(NATURE).getValue() * 3 / 5), carried(caster), "one to pay, one to turn");
	}

	/**
	 * Tests what alchemy refuses, using nothing up: coins, untradeable items,
	 * and coins that would not fit.
	 */
	@Test
	public void testAlchemyRefusals() {
		carry(FIRE, 100, NATURE, 10, COINS, 50, 6570, 1);
		Map<Integer, Integer> before = carried(caster);
		messages(caster);
		cast("high_alchemy", "2");
		cast("high_alchemy", "3");
		assertEquals(2, messages(caster).size());
		assertEquals(before, carried(caster));

		carry(FIRE, 100, NATURE, 10, NOTED_WHIP, 5); // a stack, and no slot for coins
		fill();
		before = carried(caster);
		cast("high_alchemy", "2");
		assertEquals(before, carried(caster));
		assertEquals(List.of("You do not have enough space in your inventory."), messages(caster));

		carry(FIRE, 100, NATURE, 10, WHIP, 1, COINS, Integer.MAX_VALUE - 5);
		before = carried(caster);
		cast("high_alchemy", "2");
		assertEquals(before, carried(caster), "more coins than can be");
		assertEquals(List.of("You do not have enough space in your inventory."), messages(caster));

		carry(FIRE, 5, NATURE, 1, WHIP, 1); // the whip's own slot will do
		fill();
		cast("high_alchemy", "2");
		assertTrue(carried(caster).containsKey(COINS));
		assertEquals(28 - 3, caster.getInventory().getAmount(WHIP));
	}

	// --- superheating, enchanting and bones ---------------------------------

	/**
	 * Tests superheating: iron alone, steel when there is coal for it, ores
	 * short of what they need, levels, and gold with the gauntlets.
	 */
	@Test
	public void testSuperheat() {
		carry(FIRE, 100, NATURE, 100, IRON_ORE, 1);
		double smithing = experience(Skill.SMITHING);
		cast("superheat", "2");
		assertEquals(1, caster.getInventory().getAmount(2351));
		assertEquals(12.5, experience(Skill.SMITHING) - smithing, 0.001);
		fight.ticks(3);

		carry(FIRE, 100, NATURE, 100, IRON_ORE, 1, COAL, 1, COAL, 1);
		cast("superheat", "2");
		assertEquals(new TreeMap<>(Map.of(FIRE, 96, NATURE, 99, 2353, 1)), carried(caster), "steel");
		fight.ticks(3);

		carry(FIRE, 100, NATURE, 100, 451, 1, COAL, 1);
		messages(caster);
		cast("superheat", "2");
		assertEquals(List.of("You need 1 runite ore and 8 coal to make a runite bar."), messages(caster));
		cast("superheat", "3");
		assertEquals(List.of("You need to cast superheat item on ore."), messages(caster), "coal alone");
		caster.getSkillSet().setSkill(Skill.SMITHING, new Skill(0, 1, 1));
		cast("superheat", "2");
		assertEquals(List.of("You need a Smithing level of 85 to smelt that ore."), messages(caster));
		assertEquals(new TreeMap<>(Map.of(FIRE, 100, NATURE, 100, 451, 1, COAL, 1)), carried(caster));

		caster.getSkillSet().setSkill(Skill.SMITHING, new Skill(13034431, 99, 99));
		caster.getEquipment().set(EquipmentConstants.HANDS, new Item(776));
		carry(FIRE, 100, NATURE, 100, 444, 1);
		smithing = experience(Skill.SMITHING);
		cast("superheat", "2");
		assertEquals(56.2, experience(Skill.SMITHING) - smithing, 0.001);
	}

	/**
	 * Tests enchanting: each piece becomes what it should in its own slot, by
	 * its own level of the spell only.
	 */
	@Test
	public void testEnchant() {
		carry(WATER, 100, COSMIC, 100, 1637, 1, 1639, 1);
		cast("enchant_1", "2");
		assertEquals(2550, caster.getInventory().get(2).getId());
		assertEquals(99, caster.getInventory().getAmount(COSMIC));
		fight.ticks(3);
		messages(caster);
		cast("enchant_1", "3");
		assertEquals(List.of("This spell can't be cast on that item."), messages(caster));
		assertEquals(1639, caster.getInventory().get(3).getId());
		assertEquals(99, caster.getInventory().getAmount(COSMIC));
	}

	/**
	 * Tests turning bones into fruit: all of them, for one spell.
	 */
	@Test
	public void testBones() {
		carry(EARTH, 10, WATER, 10, NATURE, 10, BONES, 1, WHIP, 1, BONES, 1, BONES, 1);
		cast("bones_to_bananas", "");
		assertEquals(new TreeMap<>(Map.of(EARTH, 8, WATER, 8, NATURE, 9, WHIP, 1, BANANA, 3)), carried(caster));
		fight.ticks(3);
		messages(caster);
		cast("bones_to_bananas", "");
		assertEquals(List.of("You aren't holding any bones!"), messages(caster));
		assertEquals(9, caster.getInventory().getAmount(NATURE));
	}

	// --- teleports ----------------------------------------------------------

	/**
	 * Tests a teleport from the click to the landing: held still and busy on
	 * the way, landing within two tiles, once.
	 */
	@Test
	public void testTeleport() {
		carry(FIRE, 10, AIR, 10, LAW, 10);
		caster.getWalkingQueue().addStep(new Position(3225, 3222));
		cast("varrock_teleport", "");
		assertEquals(Map.of(FIRE, 9, AIR, 7, LAW, 9), carried(caster));
		assertTrue(caster.isBusy());
		assertTrue(caster.isMovementHeld(), "even by a push");
		cast("varrock_teleport", "");
		assertEquals(9, caster.getInventory().getAmount(LAW), "one at a time");
		fight.ticks(3);
		assertEquals(HERE, caster.getPosition(), "neither there yet nor walked on");
		fight.tick(false);
		Position landed = caster.getPosition();
		assertTrue(Math.abs(landed.getX() - 3213) + Math.abs(landed.getY() - 3424) <= 2, landed.toString());
		fight.tick(false);
		assertFalse(caster.isBusy());
		assertFalse(caster.isMovementHeld());
		assertEquals(landed, caster.getPosition());
	}

	/**
	 * Tests where a teleport lands with walls round the spot: never through
	 * one.
	 */
	@Test
	public void testLandingSpots() {
		World.getWorld().getRegionRepository().createSquare(50, 53);
		CollisionMap collision = World.getWorld().getCollisionMap();
		collision.blockFloor(3214, 3424, 0);
		collision.blockFloor(3213, 3425, 0);
		for (int i = 0; i < 300; i++) {
			Position spot = (Position) ruby("Magic::Teleports.landing_spot(Position.new(3213, 3424))");
			assertTrue(Math.abs(spot.getX() - 3213) + Math.abs(spot.getY() - 3424) <= 2, spot.toString());
			assertFalse(spot.getX() == 3214 && spot.getY() == 3424 || spot.getX() == 3213 && spot.getY() == 3425);
			assertFalse(spot.getX() == 3215 && spot.getY() == 3424 || spot.getX() == 3213 && spot.getY() == 3426, "past a wall");
		}
	}

	/**
	 * Tests dying and leaving on the way: neither arrives.
	 */
	@Test
	public void testInterruptedTeleports() {
		carry(FIRE, 10, AIR, 10, LAW, 10);
		cast("varrock_teleport", "");
		fight.tick(false);
		ruby("Combat::Specials.set_level($attacker, 3, 0); Combat.kill($attacker, $target)");
		fight.ticks(4);
		assertEquals(HERE, caster.getPosition(), "died where they stood");
		fight.ticks(10);
		assertFalse(caster.isBusy());

		ruby("Magic::Teleports.start($target, Position.new(3213, 3424, 0), Magic::Teleports::MODERN)");
		World.getWorld().unregister(other);
		fight.ticks(6);
		assertEquals(new Position(3227, 3222), other.getPosition());
	}

	/**
	 * Tests what stops a teleport, without using runes: deep Wilderness, Tele
	 * Block, and an area's say.
	 */
	@Test
	public void testTeleportRefusals() {
		carry(FIRE, 10, AIR, 10, LAW, 10);
		messages(caster);
		caster.setPosition(new Position(3100, 3520 + 20 * 8)); // level 21
		cast("varrock_teleport", "");
		assertEquals(List.of("You can't teleport above level 20 in the Wilderness."), messages(caster));
		caster.setPosition(new Position(3100, 3520 + 20 * 8 - 1)); // level 20
		ruby("Combat::Magic.teleblock($attacker, 100)");
		messages(caster);
		cast("varrock_teleport", "");
		assertEquals(1, messages(caster).size());
		ruby("Areas.define(:prison, [[3090, 3600, 3110, 3700]], no_teleport: 'There is no way out.')");
		cast("varrock_teleport", "");
		assertEquals(List.of("There is no way out."), messages(caster));
		assertEquals(10, caster.getInventory().getAmount(LAW));
		assertFalse(caster.isBusy());

		World.getWorld().getAreaMap().remove(World.getWorld().getAreaMap().find("prison"));
		fight.ticks(101); // the block wears off
		cast("varrock_teleport", "");
		assertTrue(caster.isBusy());
	}

	/**
	 * Tests a teleport spell into the Wilderness: it costs nothing until its
	 * caster has agreed to go, and is not cast if they cannot pay by then.
	 */
	@Test
	public void testTeleportIntoTheWilderness() {
		ruby("Magic::Spellbooks.switch($attacker, :ancient)");
		for (boolean kept : new boolean[] { false, true }) {
			caster.getInventory().clear();
			carry(LAW, 2, WATER, 8);
			messages(caster);
			cast("ghorrock_teleport", "");
			assertFalse(caster.isBusy());
			assertEquals(2, caster.getInventory().getAmount(LAW));
			fight.tick(false);
			caster.getInterfaceSet().interfaceClosed();
			fight.tick(false);
			if (!kept) {
				caster.getInventory().remove(LAW, 1); // dropped it
			}
			long experience = (long) caster.getSkillSet().getSkill(Skill.MAGIC).getExperience();
			ruby("Wilderness::Warning.answered($attacker, true)");
			assertEquals(kept, caster.isBusy());
			assertEquals(kept ? 0 : 1, caster.getInventory().getAmount(LAW));
			assertEquals(kept ? 0 : 8, caster.getInventory().getAmount(WATER));
			assertEquals(kept ? 106 : 0, (long) caster.getSkillSet().getSkill(Skill.MAGIC).getExperience() - experience);
			assertEquals(kept ? 0 : 1, messages(caster).size());
		}
		fight.ticks(6);
		assertTrue(Math.abs(caster.getPosition().getY() - 3873) <= 2, caster.getPosition().toString());
	}

	/**
	 * Tests a frozen player teleporting: the ice does not come along.
	 */
	@Test
	public void testFrozenTeleport() {
		carry(FIRE, 10, AIR, 10, LAW, 10);
		ruby("Combat::Magic.freeze($attacker, 30)");
		assertTrue(caster.isMovementHeld());
		cast("varrock_teleport", "");
		fight.ticks(5);
		assertNotEquals(HERE, caster.getPosition());
		assertFalse(caster.isMovementHeld());
	}

	// --- telekinetic grab ---------------------------------------------------

	/**
	 * Tests grabbing an item from afar: in sight and range, it is taken a few
	 * ticks after the cast, once; of two who grab it, the first gets it.
	 */
	@Test
	public void testTelekineticGrab() {
		GroundItems ground = World.getWorld().getGroundItems();
		Position there = new Position(3226, 3224);
		GroundItem whip = ground.spawn(WHIP, 1, there, 0);
		carry(AIR, 10, LAW, 10);
		other.getInventory().set(0, new Item(AIR, 10));
		other.getInventory().set(1, new Item(LAW, 10));
		String at = WHIP + ", Position.new(3226, 3224)";
		sent(caster);
		cast("telekinetic_grab", at);
		ruby("Magic::Utility.cast($target, Magic::Utility.find(:telekinetic_grab), " + at + ")");
		fight.tick(false);
		assertTrue(sent(other).stream().anyMatch(TileGraphicEvent.class::isInstance), "both see the impact");
		assertTrue(whip.isOnGround());
		fight.ticks(4);
		assertFalse(whip.isOnGround());
		assertEquals(1, caster.getInventory().getAmount(WHIP) + other.getInventory().getAmount(WHIP));
		assertEquals(9, caster.getInventory().getAmount(LAW));
		assertEquals(9, other.getInventory().getAmount(LAW), "spent all the same");
		long late = List.of(caster, other).stream().filter(player -> messages(player).contains("Too late, it's gone!")).count();
		assertEquals(1, late);
	}

	/**
	 * Tests grabbing through a wall, from too far off and with no room: not
	 * cast at all.
	 */
	@Test
	public void testGrabRefusals() {
		GroundItems ground = World.getWorld().getGroundItems();
		CollisionMap collision = World.getWorld().getCollisionMap();
		Position near = new Position(3222, 3225), far = new Position(3222, 3233);
		ground.spawn(WHIP, 1, near, 0);
		ground.spawn(WHIP, 1, far, 0);
		carry(AIR, 10, LAW, 10);
		for (int x = 3210; x <= 3234; x++) {
			collision.addObject(x, 3224, 0, 1, 1, 0, true);
		}
		messages(caster);
		cast("telekinetic_grab", WHIP + ", Position.new(3222, 3225)");
		fight.ticks(2);
		cast("telekinetic_grab", WHIP + ", Position.new(3222, 3233)");
		fight.ticks(2);
		assertEquals(List.of("I can't reach that!", "I can't reach that!"), messages(caster));
		World.getWorld().getRegionRepository().clear();
		World.getWorld().getRegionRepository().createSquare(50, 50);
		ground.spawn(WHIP, 1, near, 0);
		fill();
		cast("telekinetic_grab", WHIP + ", Position.new(3222, 3225)");
		fight.ticks(2);
		assertEquals(List.of("You don't have enough space in your inventory."), messages(caster));
		assertEquals(10, caster.getInventory().getAmount(LAW));
	}

	// --- teleother ----------------------------------------------------------

	/**
	 * Tests Teleother: asked, accepted, and there.
	 */
	@Test
	public void testTeleother() {
		carry(SOUL, 10, LAW, 10, WATER, 10);
		cast("teleother_falador", "$target");
		fight.tick(false);
		assertEquals(Map.of(SOUL, 9, LAW, 9, WATER, 9), carried(caster));
		assertTrue(other.getInterfaceSet().contains(12468));
		ruby("Magic::Teleother.answered($target, true)");
		assertFalse(other.getInterfaceSet().contains(12468));
		fight.ticks(4);
		assertTrue(Math.abs(other.getPosition().getX() - 2965) <= 2 && Math.abs(other.getPosition().getY() - 3379) <= 2);
		assertEquals(HERE, caster.getPosition());
	}

	/**
	 * Tests saying no, answering an offer that has gone, and asking someone
	 * who cannot be asked.
	 */
	@Test
	public void testTeleotherDeclined() {
		carry(SOUL, 10, LAW, 10, WATER, 10);
		cast("teleother_falador", "$target");
		fight.tick(false);
		ruby("Magic::Teleother.answered($target, false); Magic::Teleother.answered($target, true)");
		assertFalse(other.isBusy());

		fight.ticks(5);
		cast("teleother_falador", "$target");
		fight.tick(false);
		other.getInterfaceSet().close(); // they walk, say
		ruby("Magic::Teleother.answered($target, true)");
		assertFalse(other.isBusy(), "the offer closed with the window");

		fight.ticks(5);
		other.getInterfaceSet().openWindow(5292); // banking
		messages(caster);
		cast("teleother_falador", "$target");
		fight.tick(false);
		assertEquals(List.of("That player is busy at the moment."), messages(caster));
		other.getInterfaceSet().close();
		ruby("Combat::Magic.teleblock($target, 100)");
		cast("teleother_falador", "$target");
		fight.tick(false);
		assertEquals(List.of("That player can't be teleported from there."), messages(caster));
		assertEquals(8, caster.getInventory().getAmount(LAW), "cast twice");
	}

	// --- orbs ---------------------------------------------------------------

	/**
	 * Tests charging orbs at an obelisk: one every three ticks until the orbs
	 * run out; and that nothing happens at another element's.
	 */
	@Test
	public void testOrbs() {
		ruby("""
				module Prayer::Altars
				  class << self
				    alias_method :real_find, :find
				    alias_method :real_reached?, :reached?
				    def find(id, position) = Struct.new(:id, :position).new(id, position)
				    def reached?(*) = true
				  end
				end""");
		try {
			carry(WATER, 100, COSMIC, 100, 567, 1, 567, 1);
			cast("charge_water_orb", "2150, Position.new(3222, 3223)");
			fight.tick(false);
			assertEquals(2, caster.getInventory().getAmount(567), "the earth obelisk");
			cast("charge_water_orb", "2151, Position.new(3222, 3223)");
			fight.tick(false);
			assertEquals(new TreeMap<>(Map.of(WATER, 70, COSMIC, 97, 567, 1, 571, 1)), carried(caster));
			fight.ticks(2);
			assertEquals(1, caster.getInventory().getAmount(567));
			fight.tick(false);
			assertEquals(new TreeMap<>(Map.of(WATER, 40, COSMIC, 94, 571, 2)), carried(caster));
			messages(caster);
			fight.ticks(6);
			assertEquals(List.of("You need an unpowered orb to cast this spell."), messages(caster));
			assertNull(caster.getAction());
		} finally {
			ruby("""
					module Prayer::Altars
					  class << self
					    alias_method :find, :real_find
					    alias_method :reached?, :real_reached?
					    remove_method :real_find, :real_reached?
					  end
					end""");
		}
	}

	// --- who may cast -------------------------------------------------------

	/**
	 * Tests the common checks: the right spellbook, the level, alive, and not
	 * busy.
	 */
	@Test
	public void testChecks() {
		carry(FIRE, 100, NATURE, 100, WHIP, 1);
		Map<Integer, Integer> before = carried(caster);
		messages(caster);
		ruby("Magic::Spellbooks.switch($attacker, :ancient)");
		messages(caster);
		cast("high_alchemy", "2");
		assertEquals(List.of("You can't cast that spell from this spellbook."), messages(caster));
		ruby("Magic::Spellbooks.switch($attacker, :modern)");
		caster.getSkillSet().setSkill(Skill.MAGIC, new Skill(13034431, 54, 99));
		messages(caster);
		cast("high_alchemy", "2");
		assertEquals(List.of("You need a Magic level of 55 to cast this spell."), messages(caster));
		caster.getSkillSet().setSkill(Skill.MAGIC, new Skill(13034431, 99, 99));
		caster.setBusyUntil(World.getWorld().getTick() + 3);
		cast("high_alchemy", "2");
		assertEquals(before, carried(caster));
		assertEquals(List.of(), messages(caster));
	}

}
