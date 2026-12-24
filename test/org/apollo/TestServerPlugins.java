package org.apollo;

import static org.apollo.EmbeddedServer.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.apollo.EmbeddedServer.Place;
import org.apollo.game.GameConstants;
import org.apollo.game.event.impl.ClosedInterfaceEvent;
import org.apollo.game.event.impl.CommandEvent;
import org.apollo.game.event.impl.FirstObjectActionEvent;
import org.apollo.game.event.impl.ItemOptionEvent;
import org.apollo.game.event.impl.MagicOnGroundItemEvent;
import org.apollo.game.event.impl.MagicOnItemEvent;
import org.apollo.game.event.impl.MagicOnObjectEvent;
import org.apollo.game.event.impl.MagicOnPlayerEvent;
import org.apollo.game.event.impl.PlayerActionEvent;
import org.apollo.game.event.impl.SecondObjectActionEvent;
import org.apollo.game.event.impl.WalkEvent;
import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.World;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.inter.bank.BankConstants;
import org.apollo.game.model.inter.quest.QuestConstants;
import org.apollo.game.model.inv.SynchronizationInventoryListener;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Uses everything the plugins add to the game on the whole server, as a
 * client does: every command, and every click, login and logout a plugin asks
 * to hear of. What each does in detail is tested elsewhere. This is whether a
 * player can get to it.
 * <p>
 * Once all of it has run, {@link PluginHooks} checks that nothing was left
 * out. A plugin's new hook fails these tests until there is one that uses it.
 */
@Timeout(120)
public final class TestServerPlugins {

	/**
	 * The inventory's interface.
	 */
	private static final int INVENTORY = SynchronizationInventoryListener.INVENTORY_ID;

	/**
	 * The combat tab and the magic tab.
	 */
	private static final int COMBAT_TAB = 0, MAGIC_TAB = 6;

	/**
	 * Runes.
	 */
	private static final int FIRE = 554, WATER = 555, AIR = 556, EARTH = 557, MIND = 558, DEATH = 560, NATURE = 561, LAW = 563,
			COSMIC = 564, BLOOD = 565, SOUL = 566;

	/**
	 * Other items.
	 */
	private static final int COINS = 995, WHIP = 4151, STAFF = 1381, SHORTBOW = 841, BRONZE_ARROW = 882, SCIMITAR = 1333, BONES = 526;

	/**
	 * What the client draws the combat tab by: the stance lit, autocasting and
	 * the special attack bar.
	 */
	private static final int STANCE_CONFIG = 43, AUTOCAST_CONFIG = 108, SPECIAL_CONFIG = 301;

	/**
	 * What the bank's "Note" and "Item" buttons are lit by.
	 */
	private static final int NOTES_CONFIG = 115;

	/**
	 * The first prayer, Thick Skin.
	 */
	private static final int THICK_SKIN = 5609, THICK_SKIN_CONFIG = 83;

	/**
	 * The commands only administrators have, and some words to go with them.
	 */
	private static final List<String> ADMIN_COMMANDS = List.of("destroy " + COINS, "empty", "grounditems", "pos", "tele 3200 3200", "area",
			"spellbook ancient", "pvp", "heal");

	/**
	 * Where the players' games are saved.
	 */
	@TempDir
	static Path saves;

	/**
	 * What has been used of the plugins.
	 */
	private static PluginHooks hooks;

	/**
	 * How many of the tests have run.
	 */
	private static int run;

	/**
	 * Starts the server.
	 * @throws Exception if it does not start.
	 */
	@BeforeAll
	public static void start() throws Exception {
		hooks = new PluginHooks();
		EmbeddedServer.start(saves);
		hooks.loaded();
	}

	/**
	 * Stops the server, and checks that no hook was left out, unless only some
	 * of the tests were asked for.
	 * @throws IOException if a script cannot be read.
	 */
	@AfterAll
	public static void stop() throws IOException {
		long tests = Stream.of(TestServerPlugins.class.getDeclaredMethods()).filter(method -> method.isAnnotationPresent(Test.class)).count();
		if (EmbeddedServer.stop() && run == tests) {
			List<String> unused = hooks.unused();
			assertTrue(unused.isEmpty(), "No test here uses these lines of the plugins' hooks:\n" + String.join("\n", unused));
		}
	}

	/**
	 * Counts the tests.
	 */
	@BeforeEach
	public void count() {
		run++;
	}

	/**
	 * Logs an administrator in.
	 * @param name Their name.
	 * @param x Their x coordinate.
	 * @param y Their y coordinate.
	 * @return Their client.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	private static EmbeddedClient logInAdmin(String name, int x, int y) throws InterruptedException {
		EmbeddedClient client = logIn(name, x, y);
		client.player().setPrivilegeLevel(Player.PrivilegeLevel.ADMINISTRATOR);
		return client;
	}

	/**
	 * Has a player type a command, and gets what it says.
	 * @param client Their client.
	 * @param command The command.
	 * @return The messages it was answered with.
	 */
	private static List<String> type(EmbeddedClient client, String command) {
		client.messages().clear();
		client.send(new CommandEvent(command));
		pulse(1);
		return List.copyOf(client.messages());
	}

	/**
	 * Has a player click a button.
	 * @param client Their client.
	 * @param button The button.
	 */
	private static void click(EmbeddedClient client, int button) {
		client.press(button);
		pulse(1);
	}

	/**
	 * Raises all of a player's skills to 99.
	 * @param player The player.
	 */
	private static void master(Player player) {
		for (int id = 0; id < player.getSkillSet().size(); id++) {
			player.getSkillSet().setSkill(id, new Skill(SkillSet.getExperienceForLevel(99), 99, 99));
		}
	}

	/**
	 * Puts a thousand of each of some items in a player's inventory.
	 * @param player The player.
	 * @param ids The items.
	 */
	private static void carry(Player player, int... ids) {
		for (int id : ids) {
			player.getInventory().add(id, 1000);
		}
	}

	/**
	 * Has a player hold a weapon.
	 * @param player The player.
	 * @param id The weapon.
	 */
	private static void wield(Player player, int id) {
		player.getEquipment().set(EquipmentConstants.WEAPON, new Item(id));
	}

	/**
	 * Gets a skill's level.
	 * @param player The player.
	 * @param skill The skill.
	 * @return The level it is at now.
	 */
	private static int level(Player player, int skill) {
		return player.getSkillSet().getSkill(skill).getCurrentLevel();
	}

	/**
	 * Sets a skill's level.
	 * @param player The player.
	 * @param skill The skill.
	 * @param current The level it is at now.
	 * @param maximum The level it has been trained to.
	 */
	private static void setLevel(Player player, int skill, int current, int maximum) {
		player.getSkillSet().setSkill(skill, new Skill(SkillSet.getExperienceForLevel(maximum), current, maximum));
	}

	/**
	 * Tests {@code ::item}, {@code ::destroy}, {@code ::empty} and
	 * {@code ::grounditems}.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testItemCommands() throws InterruptedException {
		EmbeddedClient client = logInAdmin("itemadmin", 3215, 3215);
		Player player = client.player();
		assertEquals(List.of("Syntax: ::item [id] [amount=1]"), type(client, "item"));
		type(client, "item " + WHIP);
		type(client, "item " + COINS + " 100");
		assertEquals(1, player.getInventory().getAmount(WHIP));
		assertEquals(100, player.getInventory().getAmount(COINS));

		assertEquals(List.of("Syntax: ::destroy [id] [amount=1]"), type(client, "destroy 1 2 3"));
		type(client, "destroy " + COINS);
		assertEquals(99, player.getInventory().getAmount(COINS));
		type(client, "destroy " + COINS + " 9");
		assertEquals(90, player.getInventory().getAmount(COINS));
		type(client, "empty");
		assertEquals(0, player.getInventory().size());

		int others = World.getWorld().getGroundItems().size();
		World.getWorld().getGroundItems().drop(player.getEncodedName(), COINS, 5, player.getPosition());
		World.getWorld().getGroundItems().drop(player.getEncodedName() + 1, WHIP, 1, player.getPosition());
		assertEquals(List.of(others + 2 + " items on the ground; 2 on your tile, 1 of them yours."), type(client, "grounditems"));
	}

	/**
	 * Tests {@code ::pos}, {@code ::tele}, {@code ::area} and {@code ::home}.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testPlaceCommands() throws InterruptedException {
		EmbeddedClient client = logInAdmin("traveller", 3215, 3216);
		Player player = client.player();
		assertEquals(List.of("You are at: " + player.getPosition()), type(client, "pos"));
		assertEquals(List.of("3215, 3216, plane 0: Wilderness level 0, single-way combat.", "There are no areas here."), type(client, "area"));

		assertEquals(List.of("Syntax: ::tele [x] [y] [z=0]"), type(client, "tele 3200"));
		type(client, "tele 3200 3210 1");
		assertEquals(new Position(3200, 3210, 1), player.getPosition());
		type(client, "tele 3200 3210");
		assertEquals(new Position(3200, 3210), player.getPosition());

		player.teleport(new Position(3200, 3525)); // in the Wilderness, in one of its multi-way zones
		pulse(1);
		List<String> area = type(client, "area");
		assertEquals("3200, 3525, plane 0: Wilderness level 1, multi-way combat.", area.get(0));
		assertTrue(area.contains("wilderness_multi_combat: multi true"), area.toString());

		type(client, "home");
		pulse(4);
		assertTrue(player.getPosition().getDistance(GameConstants.HOME) <= 2, player.getPosition().toString());
	}

	/**
	 * Tests the commands that only show or open something, those that are not
	 * in a plugin among them, and {@code ::max}.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testOtherCommands() throws InterruptedException {
		EmbeddedClient client = logIn("typist", 3215, 3217);
		Player player = client.player();
		assertEquals(List.of("Hello, World!"), type(client, "hello"));

		type(client, "bank");
		assertTrue(player.getInterfaceSet().contains(BankConstants.BANK_WINDOW_ID));
		assertEquals(List.of("Syntax: ::interface [id]"), type(client, "interface bank"));
		type(client, "interface 1908");
		assertTrue(player.getInterfaceSet().contains(1908));

		type(client, "credits");
		assertTrue(player.getInterfaceSet().contains(QuestConstants.QUEST_INTERFACE));
		assertTrue(client.texts().containsValue("Graham"), client.texts().toString());
		assertEquals(List.of("Syntax: ::changepassword [current password] [new password]"), type(client, "changepassword"));

		type(client, "max");
		for (int id = 0; id < player.getSkillSet().size(); id++) {
			assertEquals(99, level(player, id), Skill.getName(id));
		}
	}

	/**
	 * Gets a name without what the cache may write differently: it has
	 * "Ahrims hood" for Ahrim's hood.
	 * @param name The name.
	 * @return Its letters and digits, in lower case.
	 */
	private static String letters(String name) {
		return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
	}

	/**
	 * Tests {@code ::maxbank}, as an ordinary player: 1,000,000 of every item
	 * in {@code data/maxbank.txt}, in its order, each the item it is named as
	 * there. It takes nothing away, twice is the same as once, and the bank
	 * is saved.
	 * @throws Exception if the list cannot be read, or the thread is
	 *     interrupted.
	 */
	@Test
	public void testMaxBank() throws Exception {
		List<Integer> ids = new ArrayList<>();
		for (String line : Files.readAllLines(Path.of("data", "maxbank.txt"))) {
			String[] fields = line.split("\t");
			ItemDefinition item = ItemDefinition.forId(Integer.parseInt(fields[0]));
			// the cache has no colour in "Mystic hat (blue)"
			assertTrue(letters(fields[1]).startsWith(letters(item.getName())), line + " is " + item.getName());
			assertFalse(item.isNote(), line);
			ids.add(item.getId());
		}
		assertEquals(125, ids.size());

		EmbeddedClient client = logIn("hoarder", 3215, 3219);
		Player player = client.player();
		assertEquals(List.of("Your bank now has 1,000,000 of each of 125 items."), type(client, "maxbank"));
		assertEquals(125, player.getBank().size());
		for (int slot = 0; slot < ids.size(); slot++) {
			assertEquals(ids.get(slot), player.getBank().get(slot).getId());
			assertEquals(1_000_000, player.getBank().get(slot).getAmount());
		}
		assertTrue(client.shows(BankConstants.BANK_INVENTORY_ID, player.getBank()));
		assertEquals(0, player.getInventory().size());

		player.getBank().clear();
		player.getBank().set(0, new Item(BONES, 3));
		player.getBank().set(1, new Item(WHIP, 10));
		player.getBank().set(2, new Item(COINS, 5_000_000));
		for (int time = 0; time < 2; time++) {
			type(client, "maxbank");
			assertEquals(126, player.getBank().size());
			assertEquals(3, player.getBank().get(0).getAmount(), "not in the list");
			assertEquals(1_000_000, player.getBank().get(1).getAmount(), "had fewer");
			assertEquals(5_000_000, player.getBank().get(2).getAmount(), "had more");
		}

		client.disconnect();
		pulse(1);
		player = comeBack("hoarder").enter();
		assertEquals(126, player.getBank().size());
		for (int id : ids) {
			assertEquals(id == COINS ? 5_000_000 : 1_000_000, player.getBank().getAmount(id));
		}
	}

	/**
	 * Tests {@code ::maxbank} with a bank that has room for only some of it:
	 * what is there stays, what fits is added, and the player is told.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testMaxBankWithoutRoom() throws InterruptedException {
		EmbeddedClient client = logIn("packrat", 3215, 3220);
		Player player = client.player();
		int others = player.getBank().capacity() - 2;
		player.getBank().transact(() -> {
			for (int slot = 0; slot < others; slot++) {
				player.getBank().set(slot, new Item(BONES, 7));
			}
			return true;
		});
		assertEquals(List.of("Not enough bank space: 123 of the 125 items did not fit."), type(client, "maxbank"));
		assertEquals(0, player.getBank().freeSlots());
		assertEquals(7 * others, player.getBank().getAmount(BONES));
		assertEquals(1_000_000, player.getBank().getAmount(COINS));
		assertEquals(0, player.getBank().getAmount(WHIP));
	}

	/**
	 * Tests that the administrators' commands do nothing for anyone else, a
	 * moderator included.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testAdminCommands() throws InterruptedException {
		EmbeddedClient client = logIn("commoner", 3215, 3218);
		Player player = client.player();
		carry(player, COINS);
		setLevel(player, Skill.ATTACK, 1, 50);
		for (Player.PrivilegeLevel level : List.of(Player.PrivilegeLevel.STANDARD, Player.PrivilegeLevel.MODERATOR)) {
			player.setPrivilegeLevel(level);
			for (String command : ADMIN_COMMANDS) {
				assertEquals(List.of(), type(client, command), command);
			}
		}
		assertEquals(1000, player.getInventory().getAmount(COINS));
		assertEquals(new Position(3215, 3218), player.getPosition());
		assertTrue(level(player, Skill.ATTACK) < 10, "not healed");
		assertNotEquals(12855, client.tabs().get(MAGIC_TAB));
	}

	/**
	 * Tests {@code ::style}, {@code ::retaliate}, {@code ::combat} with each
	 * kind of weapon, and {@code ::heal}.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testFightCommands() throws InterruptedException {
		EmbeddedClient client = logInAdmin("tactician", 3215, 3219);
		Player player = client.player();
		master(player);
		assertEquals(List.of("You fight with Punch (crush, accurate). Use ::style [punch|kick|block] to change."), type(client, "style"));
		assertEquals(List.of("You now fight with Kick (crush, aggressive)."), type(client, "style KICK"));
		assertEquals(1, client.configs().get(STANCE_CONFIG));
		assertEquals(List.of("You now fight with Block (crush, defensive)."), type(client, "style defensive"));
		assertEquals(List.of("Your weapon has no headbutt style. Choose one of: punch, kick, block."), type(client, "style headbutt"));

		assertEquals(List.of("Auto retaliate is now off."), type(client, "retaliate"));
		assertEquals(1, client.configs().get(172));
		assertEquals(List.of("Auto retaliate is now on."), type(client, "retaliate"));
		assertEquals(0, client.configs().get(172));

		wield(player, WHIP);
		List<String> whip = type(client, "combat");
		assertTrue(whip.get(0).startsWith("Abyssal whip (Whip): speed 4, "), whip.toString());
		assertTrue(whip.get(1).contains("strength +82"), whip.toString());
		assertEquals("Special: Energy Drain, 50%; energy 100%.", whip.get(2));
		wield(player, SHORTBOW);
		assertTrue(type(client, "combat").get(1).contains("ammo none"), client.messages().toString());
		player.getEquipment().set(EquipmentConstants.ARROWS, new Item(BRONZE_ARROW, 50));
		assertTrue(type(client, "combat").get(1).contains("ammo Bronze arrow (+7)"), client.messages().toString());
		wield(player, STAFF);
		click(client, 1830); // Wind Strike, from the menu
		assertTrue(type(client, "combat").get(0).startsWith("Autocasting Wind Strike with Staff of air: speed 5, max hit 2"), client.messages().toString());

		setLevel(player, Skill.ATTACK, 1, 99);
		player.setAttribute("combat.special_energy", 0);
		player.getRunEnergy().setEnergy(0);
		type(client, "heal");
		assertEquals(99, level(player, Skill.ATTACK));
		assertTrue(type(client, "combat").get(0).startsWith("Autocasting"));
		assertEquals(100, ((Number) player.getAttribute("combat.special_energy")).intValue());
		assertTrue(player.getRunEnergy().getEnergy() > 0);
	}

	/**
	 * Tests that {@code ::pvp} lets players fight everywhere, says so to all of
	 * them, puts "Attack" on their menus, and takes it off again.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testPvpCommand() throws InterruptedException {
		EmbeddedClient admin = logInAdmin("warlord", 3215, 3220);
		EmbeddedClient other = logIn("civilian", 3216, 3220);
		assertFalse(other.options().containsKey(1));
		assertEquals(List.of("Player combat is now allowed everywhere."), type(admin, "pvp"));
		try {
			assertEquals("Attack", other.options().get(1));
			assertTrue(other.messages().contains("Player combat is now allowed everywhere."), other.messages().toString());
		} finally {
			assertEquals(List.of("Player combat is now allowed only in the Wilderness."), type(admin, "pvp"));
		}
		assertFalse(other.options().containsKey(1));
	}

	/**
	 * Tests that a player with the Ancient spellbook, by {@code ::spellbook}
	 * or by praying at its altar, still has it when they come back, and that
	 * praying again takes it away.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testSpellbooks() throws InterruptedException {
		EmbeddedClient client = logInAdmin("scholar", 3215, 3221);
		assertEquals(List.of("You use the modern spellbook. Use ::spellbook [modern|ancient] to change."), type(client, "spellbook"));
		assertEquals(List.of("Your spellbook is now the ancient one."), type(client, "spellbook ANCIENT"));
		assertEquals(12855, client.tabs().get(MAGIC_TAB));
		client.disconnect();
		pulse(1);

		client = comeBack("scholar");
		Player player = client.enter();
		pulse(1);
		assertEquals(12855, client.tabs().get(MAGIC_TAB), "after coming back");
		Place altar = find(6552);
		for (int book : new int[] { 1151, 12855 }) {
			player.teleport(altar.beside());
			pulse(1);
			client.send(new FirstObjectActionEvent(6552, altar.object().position()));
			pulse(3);
			assertEquals(book, client.tabs().get(MAGIC_TAB), client.messages().toString());
		}
	}

	/**
	 * Tests what a client is told as its player logs in, if it still shows how
	 * things were when it lost its connection.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testLoggingInAgain() throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, "disconnected");
		client.enter();
		client.showLeftovers();
		pulse(1);
		assertFalse(client.showsMultiCombat(), "the crossed swords");
		assertFalse(client.options().containsKey(1), "the Attack option");
		assertEquals(0, client.configs().get(THICK_SKIN_CONFIG), "a prayer");
		assertEquals(0, client.configs().get(AUTOCAST_CONFIG), "autocasting");
		assertEquals("(none set)", client.texts().get(352), "the spell autocast");
		assertEquals(0, client.configs().get(NOTES_CONFIG), "withdrawing notes");
		assertEquals("Unarmed", client.texts().get(5857), "the combat tab");
		wield(client.player(), WHIP);
		assertEquals(12290, client.tabs().get(COMBAT_TAB), "the tab follows the weapon from then on");
	}

	/**
	 * Tests that poison and a skull are still there when a player comes back.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testPoisonAndSkullsLast() throws InterruptedException {
		EmbeddedClient client = logIn("outlaw", 3215, 3222);
		client.player().setAttribute("combat.poison", 20);
		client.player().setAttribute("combat.skull_ticks_left", 500);
		client.disconnect();
		pulse(1);

		Player player = comeBack("outlaw").enter();
		pulse(1);
		assertTrue(player.isSkulled());
		assertEquals(10, level(player, Skill.HITPOINTS));
		pulse(31);
		assertEquals(6, level(player, Skill.HITPOINTS));
	}

	/**
	 * Tests that a player saved as they were dying comes back alive, at home.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testComingBackDead() throws InterruptedException {
		EmbeddedClient client = logIn("ghost", 3215, 3223);
		setLevel(client.player(), Skill.HITPOINTS, 0, 10);
		client.disconnect();
		pulse(1);

		Player player = comeBack("ghost").enter();
		pulse(1);
		assertEquals(10, level(player, Skill.HITPOINTS));
		assertEquals(GameConstants.HOME, player.getPosition());
	}

	/**
	 * Tests attacking a player from the right-click menu, that neither can
	 * leave until it is over, by {@code ::home} or by closing the client, and
	 * the logout button.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testAttackingAndLeaving() throws InterruptedException {
		EmbeddedClient attacker = logIn("bandit", 3110, 3522);
		EmbeddedClient victim = logIn("pilgrim", 3111, 3522);
		Player prey = victim.player();
		master(attacker.player());
		master(prey);
		attacker.send(new PlayerActionEvent(1, prey.getIndex()));
		pulse(4);
		assertNotNull(attacker.player().getAction());

		assertEquals(List.of("You can't use ::home until 10 seconds after the end of combat."), type(attacker, "home"));
		click(attacker, 2458);
		assertTrue(attacker.isConnected());
		victim.disconnect();
		pulse(3);
		assertSame(prey, victim.player(), "still there to be fought");
		attacker.player().stopAction();
		prey.stopAction();
		pulse(20);
		assertNull(victim.player());
		click(attacker, 2458);
		pulse(1);
		assertFalse(attacker.isConnected());
	}

	/**
	 * Tests casting a spell of combat on a player, until it freezes them, and
	 * clicking to walk whilst frozen.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testFreezing() throws InterruptedException {
		EmbeddedClient caster = logIn("iceman", 3120, 3522);
		EmbeddedClient victim = logIn("skater", 3123, 3522);
		Player prey = victim.player();
		master(caster.player());
		master(prey);
		caster.player().setAttribute("magic.spellbook", "ancient");
		carry(caster.player(), DEATH, BLOOD, WATER);
		for (int ticks = 0; !victim.messages().contains("You have been frozen!"); ticks++) {
			assertTrue(ticks < 300, "never frozen: " + caster.messages());
			setLevel(prey, Skill.HITPOINTS, 99, 99);
			setLevel(caster.player(), Skill.HITPOINTS, 99, 99);
			prey.stopAction();
			caster.send(new MagicOnPlayerEvent(prey.getIndex(), 12891)); // Ice Barrage
			pulse(1);
		}
		caster.player().stopAction();
		Position frozen = prey.getPosition();
		victim.send(new WalkEvent(new Position[] { new Position(frozen.getX() + 1, frozen.getY()) }, false));
		pulse(3);
		assertTrue(victim.messages().contains("A magical force stops you from moving."), victim.messages().toString());
		assertEquals(frozen, prey.getPosition());
		assertTrue(caster.player().getInventory().getAmount(DEATH) < 1000);
	}

	/**
	 * Tests the spells that are cast from the spellbook alone: Charge, and
	 * Bones to Bananas.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testSpellsOnOneself() throws InterruptedException {
		EmbeddedClient client = logIn("charger", 3215, 3224);
		Player player = client.player();
		master(player);
		carry(player, FIRE, AIR, BLOOD, EARTH, WATER, NATURE);
		click(client, 1193);
		assertTrue(client.messages().contains("You feel charged with magic power."), client.messages().toString());
		assertEquals(997, player.getInventory().getAmount(BLOOD));

		player.getInventory().add(BONES);
		click(client, 1159);
		assertEquals(1, player.getInventory().getAmount(1963), client.messages().toString());
	}

	/**
	 * Tests the spells that are cast on something: alchemy on an item carried,
	 * Telekinetic Grab on one that lies about, and an orb at its obelisk.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testSpellsOnThings() throws InterruptedException {
		EmbeddedClient client = logIn("alchemist", 3222, 3222);
		Player player = client.player();
		master(player);
		player.getInventory().set(0, new Item(SCIMITAR));
		carry(player, FIRE, AIR, LAW, NATURE, COSMIC);
		player.getInventory().add(567); // an unpowered orb
		client.send(new MagicOnItemEvent(INVENTORY, 0, SCIMITAR, 1162));
		pulse(1);
		int coins = ItemDefinition.forId(SCIMITAR).getValue() * 2 / 5;
		assertEquals(coins, player.getInventory().getAmount(COINS), client.messages().toString());

		pulse(5);
		Position there = new Position(3222, 3219);
		World.getWorld().getGroundItems().drop(player.getEncodedName(), COINS, 10, there);
		client.send(new MagicOnGroundItemEvent(COINS, there.getX(), there.getY(), 1168));
		pulse(5);
		assertEquals(coins + 10, player.getInventory().getAmount(COINS), client.messages().toString());

		Place obelisk = find(2152);
		player.teleport(obelisk.beside());
		pulse(5);
		client.send(new MagicOnObjectEvent(2152, obelisk.object().position().getX(), obelisk.object().position().getY(), 1186));
		pulse(2);
		assertEquals(1, player.getInventory().getAmount(573), client.messages().toString());
	}

	/**
	 * Tests Teleother: the one it is cast on is asked, stays if they decline,
	 * and goes if they accept.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testTeleother() throws InterruptedException {
		EmbeddedClient caster = logIn("summoner", 3222, 3224);
		EmbeddedClient target = logIn("passenger", 3224, 3224);
		Player passenger = target.player();
		master(caster.player());
		carry(caster.player(), SOUL, LAW);
		Position here = passenger.getPosition();
		for (int button : new int[] { 12568, 12566 }) { // decline, then accept
			assertEquals(here, passenger.getPosition());
			caster.send(new MagicOnPlayerEvent(passenger.getIndex(), 12455));
			pulse(2);
			assertTrue(passenger.getInterfaceSet().contains(12468), caster.messages().toString());
			assertEquals("Camelot", target.texts().get(12560));
			click(target, button);
			assertFalse(passenger.getInterfaceSet().isOpen());
			pulse(6);
		}
		assertTrue(passenger.getPosition().getDistance(new Position(2757, 3478)) <= 3, passenger.getPosition().toString());
	}

	/**
	 * Tests the combat tab: a style, the special attack bar, and auto
	 * retaliate on the player controls tab.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testCombatTab() throws InterruptedException {
		EmbeddedClient client = logIn("duellist", 3215, 3227);
		Player player = client.player();
		master(player);
		wield(player, WHIP);
		click(client, 12296);
		assertTrue(type(client, "style").get(0).startsWith("You fight with Deflect "), client.messages().toString());

		click(client, 12311);
		assertEquals(1, client.configs().get(SPECIAL_CONFIG));
		click(client, 12311);
		assertEquals(0, client.configs().get(SPECIAL_CONFIG));

		click(client, 151);
		assertEquals(false, player.getAttribute("combat.auto_retaliate"));
		click(client, 150);
		assertEquals(true, player.getAttribute("combat.auto_retaliate"));
	}

	/**
	 * Tests a staff's tab: choosing a spell, thinking better of it, choosing
	 * one, switching it off and on, and hitting someone with it.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testAutocasting() throws InterruptedException {
		EmbeddedClient client = logIn("autocaster", 3130, 3522);
		EmbeddedClient victim = logIn("scarecrow", 3133, 3522);
		Player player = client.player();
		master(player);
		master(victim.player());
		carry(player, AIR, MIND);
		wield(player, STAFF);
		click(client, 353);
		assertEquals(1829, client.tabs().get(COMBAT_TAB));
		click(client, 2004); // cancel
		assertEquals(328, client.tabs().get(COMBAT_TAB));
		assertEquals(0, client.configs().get(AUTOCAST_CONFIG));

		click(client, 353);
		click(client, 1830);
		assertEquals(328, client.tabs().get(COMBAT_TAB));
		assertEquals("Wind Strike", client.texts().get(352));
		assertEquals(3, client.configs().get(AUTOCAST_CONFIG));
		click(client, 349);
		assertEquals(2, client.configs().get(AUTOCAST_CONFIG));
		click(client, 349);
		assertEquals(3, client.configs().get(AUTOCAST_CONFIG));

		client.send(new PlayerActionEvent(1, victim.player().getIndex()));
		pulse(3);
		assertTrue(player.getInventory().getAmount(MIND) < 1000, client.messages().toString());
		player.stopAction();
		click(client, 334); // a stance: back to the staff itself
		assertEquals(2, client.configs().get(AUTOCAST_CONFIG));
		assertEquals(2, client.configs().get(STANCE_CONFIG));

		click(client, 349);
		assertEquals(3, client.configs().get(AUTOCAST_CONFIG));
		assertEquals(-1, client.configs().get(STANCE_CONFIG));
		assertEquals(List.of("You now fight with Pound (crush, aggressive)."), type(client, "style pound"));
		assertEquals(2, client.configs().get(AUTOCAST_CONFIG), "the command does what the button does");
		assertEquals(1, client.configs().get(STANCE_CONFIG));

		click(client, 349);
		assertEquals(-1, client.configs().get(STANCE_CONFIG));
		player.setPrivilegeLevel(Player.PrivilegeLevel.ADMINISTRATOR);
		type(client, "spellbook ancient");
		assertEquals(0, client.configs().get(AUTOCAST_CONFIG), "the other book does not have the spell");
		assertEquals(1, client.configs().get(STANCE_CONFIG));
	}

	/**
	 * Tests a prayer: on, off, and out once its player's points are gone,
	 * which come back at an altar.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testPraying() throws InterruptedException {
		EmbeddedClient client = logIn("monk", 3215, 3229);
		Player player = client.player();
		setLevel(player, Skill.PRAYER, 1, 50);
		click(client, THICK_SKIN);
		assertEquals(1, client.configs().get(THICK_SKIN_CONFIG));
		click(client, THICK_SKIN);
		assertEquals(0, client.configs().get(THICK_SKIN_CONFIG));
		click(client, THICK_SKIN);
		pulse(62);
		assertEquals(0, client.configs().get(THICK_SKIN_CONFIG));
		assertEquals(0, level(player, Skill.PRAYER));

		Place altar = find(409);
		player.teleport(altar.beside());
		pulse(1);
		client.send(new FirstObjectActionEvent(409, altar.object().position()));
		pulse(3);
		assertEquals(50, level(player, Skill.PRAYER), client.messages().toString());
	}

	/**
	 * Tests the first option of two items: burying bones, and drinking a
	 * potion, which cures poison.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testItemOptions() throws InterruptedException {
		EmbeddedClient client = logIn("healer", 3215, 3230);
		Player player = client.player();
		player.getInventory().set(0, new Item(BONES));
		player.getInventory().set(1, new Item(2446));
		player.setAttribute("combat.poison", 20);
		client.send(new ItemOptionEvent(1, INVENTORY, BONES, 0));
		client.send(new ItemOptionEvent(1, INVENTORY, 2446, 1));
		pulse(1);
		assertNull(player.getInventory().get(0));
		assertEquals(4.5, player.getSkillSet().getSkill(Skill.PRAYER).getExperience());
		assertEquals(175, player.getInventory().get(1).getId());
		assertTrue(((Number) player.getAttribute("combat.poison")).intValue() < 0, "immune");
	}

	/**
	 * Tests the objects that do something: a bank's booth and deposit box, a
	 * dummy to hit, a rock to look at and to mine, and one with nothing in it.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testObjects() throws InterruptedException {
		EmbeddedClient client = logIn("tourist", 3215, 3231);
		Player player = client.player();
		Place booth = find(2213), box = find(9398), dummy = find(823), rock = find(2090);
		player.teleport(booth.beside());
		pulse(1);
		client.send(new SecondObjectActionEvent(2213, booth.object().position()));
		pulse(2);
		assertTrue(player.getInterfaceSet().contains(BankConstants.BANK_WINDOW_ID));
		player.teleport(box.beside());
		pulse(1);
		client.send(new FirstObjectActionEvent(9398, box.object().position()));
		pulse(2);
		assertTrue(player.getInterfaceSet().contains(BankConstants.DEPOSIT_BOX_WINDOW_ID));

		player.teleport(dummy.beside());
		pulse(1);
		client.send(new SecondObjectActionEvent(823, dummy.object().position()));
		pulse(4);
		assertTrue(client.messages().contains("You hit the dummy."), client.messages().toString());
		assertEquals(5, player.getSkillSet().getSkill(Skill.ATTACK).getExperience());
		setLevel(player, Skill.ATTACK, 8, 8);
		client.send(new SecondObjectActionEvent(823, dummy.object().position()));
		pulse(4);
		assertTrue(client.messages().contains("There is nothing more you can learn from hitting a dummy."), client.messages().toString());

		player.teleport(rock.beside());
		pulse(1);
		client.send(new SecondObjectActionEvent(2090, rock.object().position()));
		pulse(8);
		assertTrue(client.messages().contains("This rock contains copper."), client.messages().toString());
		player.getInventory().add(1265);
		client.send(new FirstObjectActionEvent(2090, rock.object().position()));
		pulse(20);
		assertEquals(1, player.getInventory().getAmount(436), client.messages().toString());

		Place empty = find(450);
		player.teleport(empty.beside());
		pulse(1);
		client.send(new SecondObjectActionEvent(450, empty.object().position()));
		pulse(2);
		assertTrue(client.messages().contains("There is currently no ore available in this rock."), client.messages().toString());
	}

	/**
	 * Tests walking into the Wilderness: the warning's answers.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testWildernessWarning() throws InterruptedException {
		EmbeddedClient client = logIn("rambler", 3087, 3518);
		Player player = client.player();
		for (int answer : new int[] { 2473, 2471 }) { // no, then yes
			client.send(new WalkEvent(new Position[] { new Position(3087, 3521) }, false));
			pulse(3);
			assertEquals(new Position(3087, 3519), player.getPosition());
			client.send(new ClosedInterfaceEvent());
			pulse(1);
			click(client, answer);
			pulse(4);
		}
		assertEquals(new Position(3087, 3521), player.getPosition());
	}

}
