package org.apollo;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.area.Area;
import org.apollo.game.event.Event;
import org.apollo.game.event.impl.MagicOnObjectEvent;
import org.apollo.game.event.impl.MagicOnItemEvent;
import org.apollo.game.GameConstants;
import org.apollo.game.action.Action;
import org.apollo.game.GameService;
import org.apollo.game.event.handler.impl.DropItemEventHandler;
import org.apollo.game.event.impl.ButtonEvent;
import org.apollo.game.event.impl.ClosedInterfaceEvent;
import org.apollo.game.event.impl.CommandEvent;
import org.apollo.game.event.impl.FirstObjectActionEvent;
import org.apollo.game.event.impl.FourthItemActionEvent;
import org.apollo.game.event.impl.ItemOptionEvent;
import org.apollo.game.event.impl.KeepAliveEvent;
import org.apollo.game.event.impl.PickupItemEvent;
import org.apollo.game.event.impl.PlayerActionEvent;
import org.apollo.game.event.impl.SecondObjectActionEvent;
import org.apollo.game.event.impl.WalkEvent;
import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.LoginListener;
import org.apollo.game.model.LogoutListener;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.World;
import org.apollo.game.model.World.RegistrationStatus;
import org.apollo.game.model.inter.bank.BankConstants;
import org.apollo.game.model.inv.SynchronizationInventoryListener;
import org.apollo.game.model.obj.StaticObject;
import org.apollo.game.model.region.GroundItems;
import org.apollo.game.model.region.Region;
import org.apollo.io.player.impl.BinaryPlayerLoader;
import org.apollo.io.player.impl.BinaryPlayerSaver;
import org.apollo.login.LoginService;
import org.apollo.net.meta.PacketMetaDataGroup;
import org.apollo.net.release.EventEncoder;
import org.apollo.net.release.Release;
import org.apollo.net.release.r317.Release317;
import org.apollo.net.session.GameSession;
import org.apollo.security.PlayerCredentials;
import org.apollo.util.plugin.PluginContext;
import org.apollo.util.plugin.PluginManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * Plays on the whole server: the 377 cache, every plugin as it is installed,
 * and clients that send events through real sessions, one pulse at a time.
 * The other tests check what each part does; this one checks that they are
 * connected. Only the ports and the clock are missing. Skipped without the
 * cache.
 * <p>
 * It runs in a JVM of its own (see {@code pom.xml}): the plugins' listeners
 * and tasks stay in the world.
 */
@Timeout(120)
public final class TestServer {

	/**
	 * The cache.
	 */
	private static final File CACHE = new File("data/fs/377");

	/**
	 * The coins' id.
	 */
	private static final int COINS = 995;

	/**
	 * What a player loses or keeps by dying: a dragon med helm is worth less
	 * than a whip, then the platebody, the fire cape and the kiteshield.
	 */
	private static final int BONES = 526, WHIP = 4151, DRAGON_HELM = 1149, PLATEBODY = 1127, FIRE_CAPE = 6570, KITESHIELD = 1201;

	/**
	 * The bank booths' id.
	 */
	private static final int BANK_BOOTH = 2213;

	/**
	 * The bank deposit boxes' id.
	 */
	private static final int DEPOSIT_BOX = 9398;

	/**
	 * A rock with copper in it, what comes out, and what gets it out.
	 */
	private static final int COPPER_ROCK = 2090, COPPER_ORE = 436, BRONZE_PICKAXE = 1265;

	/**
	 * The logout button.
	 */
	private static final int LOGOUT = 2458;

	/**
	 * Where these players' saves are kept.
	 */
	@TempDir
	static Path saves;

	/**
	 * The services.
	 */
	private static ServerContext context;

	/**
	 * The obelisk that charges air orbs.
	 */
	private static final int AIR_OBELISK = 2152;

	/**
	 * The game.
	 */
	private static GameService game;

	/**
	 * Starts the server as {@link Server} does, without its ports or clock.
	 * @throws Exception if it does not start.
	 */
	@BeforeAll
	public static void start() throws Exception {
		Assumptions.assumeTrue(CACHE.isDirectory(), "the 377 cache is not in data/fs/377");
		game = new GameService();
		LoginService login = new LoginService(new BinaryPlayerLoader(saves), new BinaryPlayerSaver(saves));
		context = new ServerContext(new Release317(), new ServerConfig(317, 377, 1, 2, 3, 0, null), new ServiceManager(game, login));

		PluginManager plugins = new PluginManager(new PluginContext(context));
		plugins.start();
		World.getWorld().init(377, new IndexedFileSystem(CACHE, true), plugins);
	}

	/**
	 * Stops the server, which saves everyone.
	 */
	@AfterAll
	public static void stop() {
		if (context != null) {
			context.getServiceManager().stopAll();
			assertTrue(Files.exists(saves.resolve("banker.dat")));
		}
	}

	/**
	 * Runs some pulses.
	 * @param pulses How many.
	 */
	private static void pulse(int pulses) {
		for (int i = 0; i < pulses; i++) {
			game.pulse();
		}
	}

	/**
	 * Logs a player in and puts them somewhere.
	 * @param name Their name.
	 * @param x Their x coordinate.
	 * @param y Their y coordinate.
	 * @return Their client.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	private static EmbeddedClient logIn(String name, int x, int y) throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, name);
		Player player = client.enter();
		pulse(1);
		player.teleport(new Position(x, y));
		pulse(1);
		return client;
	}

	/**
	 * Tests a command, and dropping an item and picking it up again.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testItems() throws InterruptedException {
		EmbeddedClient client = logIn("dropper", 3222, 3222);
		Player player = client.player();
		assertTrue(client.messages().contains("Welcome to RuneScape."), client.messages().toString());

		client.send(new CommandEvent("item " + COINS + " 100"));
		pulse(1);
		assertEquals(100, player.getInventory().getAmount(COINS));

		client.send(new ItemOptionEvent(DropItemEventHandler.DROP_OPTION, SynchronizationInventoryListener.INVENTORY_ID, COINS, 0));
		pulse(1);
		assertEquals(0, player.getInventory().getAmount(COINS));
		assertEquals(1, World.getWorld().getGroundItems().getItems(player.getPosition()).size());

		client.send(new PickupItemEvent(COINS, 3222, 3222));
		pulse(2);
		assertEquals(100, player.getInventory().getAmount(COINS));
		client.disconnect();
		pulse(1);
		assertNull(client.player());
	}

	/**
	 * Tests that a bank booth opens the bank to a player beside it, and that
	 * one the client only says is there does not.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testBankBooth() throws InterruptedException {
		Position booth = null, beside = null;
		for (Region region : World.getWorld().getRegionRepository().getRegions()) {
			for (StaticObject object : region.getObjects()) {
				Position at = object.position();
				Position south = new Position(at.getX(), at.getY() - 1);
				if (object.id() == BANK_BOOTH && at.getHeight() == 0 && World.getWorld().getCollisionMap().getFlags(south.getX(), south.getY(), 0) == 0) {
					booth = at;
					beside = south;
				}
			}
		}
		assertNotNull(booth, "a booth with a free tile south of it");

		EmbeddedClient client = logIn("banker", 3222, 3222);
		Player player = client.player();
		client.send(new SecondObjectActionEvent(BANK_BOOTH, new Position(3222, 3223)));
		pulse(3);
		assertFalse(player.getInterfaceSet().contains(BankConstants.BANK_WINDOW_ID), "there is no booth in Lumbridge castle's yard");

		player.teleport(beside);
		pulse(1);
		client.send(new SecondObjectActionEvent(BANK_BOOTH, booth));
		pulse(2);
		assertTrue(player.getInterfaceSet().contains(BankConstants.BANK_WINDOW_ID));
	}

	/**
	 * Tests that the deposit box in Edgeville's bank opens to a player beside
	 * it, and takes what they put in.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testDepositBox() throws InterruptedException {
		Position box = new Position(3098, 3496);
		EmbeddedClient client = logIn("depositor", 3097, 3496);
		Player player = client.player();
		player.getInventory().set(0, new Item(COINS, 1000));

		client.send(new FirstObjectActionEvent(DEPOSIT_BOX, box));
		pulse(2);
		assertTrue(player.getInterfaceSet().contains(BankConstants.DEPOSIT_BOX_WINDOW_ID));
		client.send(new FourthItemActionEvent(BankConstants.DEPOSIT_BOX_INVENTORY_ID, COINS, 0));
		pulse(1);
		assertEquals(1000, player.getBank().getAmount(COINS));
		assertEquals(0, player.getInventory().size());
	}

	/**
	 * Tests mining a rock near Varrock: with nothing to mine it with, clicking
	 * it twice, and until there is ore.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testMining() throws InterruptedException {
		Position rock = new Position(3282, 3367);
		EmbeddedClient client = logIn("miner", 3283, 3367);
		Player player = client.player();
		client.send(new FirstObjectActionEvent(COPPER_ROCK, rock));
		pulse(2);
		assertTrue(client.messages().contains("You do not have a pickaxe for which you have the level to use."), client.messages().toString());

		player.getInventory().add(BRONZE_PICKAXE);
		client.send(new FirstObjectActionEvent(COPPER_ROCK, rock));
		pulse(3);
		client.send(new FirstObjectActionEvent(COPPER_ROCK, rock));
		pulse(20);
		assertEquals(1, player.getInventory().getAmount(COPPER_ORE), client.messages().toString());
		assertTrue(client.messages().contains("You manage to mine some copper."), client.messages().toString());
		assertTrue(player.getSkillSet().getSkill(Skill.MINING).getExperience() > 0);
	}

	/**
	 * Tests that a new player starts at home, and that {@code ::home} takes
	 * them back there from anywhere, as a teleport does.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testHome() throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, "newcomer");
		Player player = client.enter();
		assertEquals(GameConstants.HOME, player.getPosition());

		Position varrock = new Position(3210, 3424);
		player.teleport(varrock);
		pulse(1);
		client.send(new CommandEvent("home"));
		pulse(1);
		assertTrue(player.isBusy());
		client.send(new WalkEvent(new Position[] { new Position(3211, 3424) }, false)); // too late
		client.send(new CommandEvent("home"));
		pulse(2);
		assertEquals(varrock, player.getPosition(), "it takes as long as a spell");
		pulse(2);
		assertAtHome(player);
		assertFalse(player.isBusy());
		pulse(5);
		assertAtHome(player);
	}

	/**
	 * Tests what stops {@code ::home}: what stops a teleport, and a fight in
	 * the last ten seconds, which does not stop a spell.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testNoWayHome() throws InterruptedException {
		EmbeddedClient client = logIn("stranded", 3100, 3520 + 20 * 8); // level 21
		Player player = client.player();
		player.getSkillSet().setSkill(Skill.MAGIC, new Skill(13034431, 99, 99));
		player.getInventory().set(0, new Item(554, 100)); // fire, air and law runes
		player.getInventory().set(1, new Item(556, 100));
		player.getInventory().set(2, new Item(563, 100));
		assertRefused(client, "You can't teleport above level 20 in the Wilderness.");

		player.teleport(new Position(3100, 3520 + 20 * 8 - 1)); // level 20
		pulse(1);
		player.setAttribute("combat.teleblocked_until", World.getWorld().getTick() + 1000);
		assertRefused(client, "A teleport block has been cast on you!");
		player.setAttribute("combat.teleblocked_until", 0);

		player.setAttribute("combat.last_combat_tick", World.getWorld().getTick());
		for (int tick = 0; tick < 16; tick++) {
			assertRefused(client, "You can't use ::home until 10 seconds after the end of combat.");
		}
		client.send(new CommandEvent("home"));
		pulse(5);
		assertAtHome(player);

		player.setAttribute("combat.last_combat_tick", World.getWorld().getTick());
		client.send(new ButtonEvent(1164)); // Varrock, in a fight
		pulse(5);
		assertEquals(3424, player.getPosition().getY(), 2, client.messages().toString());
	}

	/**
	 * Checks that {@code ::home} does nothing but say why.
	 * @param client Who tries it.
	 * @param reason The reason.
	 */
	private static void assertRefused(EmbeddedClient client, String reason) {
		Position from = client.player().getPosition();
		client.messages().clear();
		client.send(new CommandEvent("home"));
		pulse(1);
		assertEquals(List.of(reason), client.messages());
		assertFalse(client.player().isBusy());
		assertEquals(from, client.player().getPosition());
	}

	/**
	 * Checks that a player is where {@code ::home} leads.
	 * @param player The player.
	 */
	private static void assertAtHome(Player player) {
		assertTrue(player.getPosition().getDistance(GameConstants.HOME) <= 2, player.getPosition().toString());
	}

	/**
	 * Tests magic outside fights as a client asks for it: charging an orb at
	 * the air obelisk in the Wilderness, alchemy, and teleporting home, during
	 * which the player can do nothing else; and the areas they go through.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testMagic() throws InterruptedException {
		Position obelisk = null, beside = null;
		for (Region region : World.getWorld().getRegionRepository().getRegions()) {
			for (StaticObject object : region.getObjects()) {
				if (object.id() == AIR_OBELISK) {
					obelisk = object.position();
				}
			}
		}
		assertNotNull(obelisk);
		for (int x = obelisk.getX() - 1; x <= obelisk.getX() + 3 && beside == null; x++) { // round its south side
			Position south = new Position(x, obelisk.getY() - 1);
			if (World.getWorld().getCollisionMap().getFlags(x, south.getY(), 0) == 0 && x >= obelisk.getX()) {
				beside = south;
			}
		}
		assertNotNull(beside);

		EmbeddedClient client = logIn("wizard", beside.getX(), beside.getY());
		Player player = client.player();
		assertEquals(List.of("wilderness"), player.getAreas().stream().map(Area::getName).toList());
		player.getSkillSet().setSkill(Skill.MAGIC, new Skill(13034431, 99, 99));
		int[][] items = { { 556, 100 }, { 564, 100 }, { 567, 1 }, { 554, 100 }, { 561, 10 }, { 563, 10 }, { 1333, 1 } };
		for (int slot = 0; slot < items.length; slot++) {
			player.getInventory().set(slot, new Item(items[slot][0], items[slot][1]));
		}

		client.send(new MagicOnObjectEvent(AIR_OBELISK, obelisk.getX(), obelisk.getY(), 1186));
		pulse(2);
		assertEquals(1, player.getInventory().getAmount(573), client.messages().toString());
		assertEquals(70, player.getInventory().getAmount(556));

		pulse(4);
		client.send(new MagicOnItemEvent(SynchronizationInventoryListener.INVENTORY_ID, 6, 4151, 1178)); // not what is there
		pulse(1);
		assertEquals(0, player.getInventory().getAmount(COINS));
		client.send(new MagicOnItemEvent(SynchronizationInventoryListener.INVENTORY_ID, 6, 1333, 1178));
		pulse(1);
		assertEquals(ItemDefinition.forId(1333).getValue() * 3 / 5, player.getInventory().getAmount(COINS));

		pulse(5);
		client.send(new ButtonEvent(1164)); // Varrock
		pulse(1);
		assertTrue(player.isBusy());
		client.send(new ItemOptionEvent(DropItemEventHandler.DROP_OPTION, SynchronizationInventoryListener.INVENTORY_ID, 554, 3));
		pulse(3);
		assertEquals(95 - 1, player.getInventory().getAmount(554), "nothing dropped on the way");
		pulse(2);
		assertTrue(player.getPosition().getY() >= 3422 && player.getPosition().getY() <= 3426, player.getPosition().toString());
		assertEquals(List.of(), player.getAreas());
		client.disconnect();
		pulse(1);
	}

	/**
	 * Tests dragging items when the server will not have it: whilst
	 * teleporting, and past the events it takes in a pulse. The client has
	 * moved them on its own screen by then, so it must be put right, or it
	 * goes on showing items in slots they are not in.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testDraggingRefused() throws InterruptedException {
		int items = SynchronizationInventoryListener.INVENTORY_ID;
		EmbeddedClient client = logIn("dragger", 3222, 3222);
		Player player = client.player();
		Inventory inventory = player.getInventory();
		inventory.set(0, new Item(BONES));
		inventory.set(1, new Item(WHIP));
		client.drag(items, 0, 1);
		pulse(1);
		assertEquals(WHIP, inventory.get(0).getId());
		assertTrue(client.shows(items, inventory), "an ordinary drag");

		client.send(new CommandEvent("home"));
		pulse(1);
		assertTrue(player.isBusy());
		client.drag(items, 0, 1);
		assertFalse(client.shows(items, inventory), "the client has moved them");
		pulse(1);
		assertEquals(WHIP, inventory.get(0).getId(), "nothing moves during a teleport");
		assertTrue(client.shows(items, inventory), "whilst teleporting");
		pulse(6);

		player.getBank().set(0, new Item(BONES));
		client.send(new CommandEvent("bank"));
		pulse(1);
		int bank = BankConstants.BANK_INVENTORY_ID;
		for (int i = 0; i < GameConstants.EVENTS_PER_PULSE; i++) {
			client.send(new KeepAliveEvent());
		}
		client.drag(items, 0, 1);
		client.drag(bank, 0, 5);
		pulse(1);
		assertEquals(WHIP, inventory.get(0).getId(), "more than a pulse's worth of events");
		assertTrue(client.shows(items, inventory), "after too many events");
		assertTrue(client.shows(bank, player.getBank()), "the bank, after too many events");
	}

	/**
	 * Tests that a player's login hooks run before anything they send is
	 * handled, however soon they send it.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testLoginHooksComeFirst() throws InterruptedException {
		int[] coins = { -1 };
		World.getWorld().addLoginListener(player -> {
			if (player.getName().equals("eager")) {
				coins[0] = player.getInventory().getAmount(COINS);
			}
		});
		EmbeddedClient client = new EmbeddedClient(context, "eager");
		Player player = client.enter();
		client.send(new CommandEvent("item " + COINS + " 5"));
		pulse(1);
		assertEquals(0, coins[0], "the hook ran first");
		assertEquals(5, player.getInventory().getAmount(COINS), "and the command after it, on the same pulse");
	}

	/**
	 * Tests plugins that fail as badly as they can, with an {@link Error}, at
	 * every step of one player's visit: nobody else notices, and the player
	 * still arrives, leaves, and gets back what a window was holding.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testFailingPlugins() throws InterruptedException {
		World world = World.getWorld();
		List<String> heard = new ArrayList<>();
		world.addLoginListener(player -> fail(player, "login"));
		world.addLoginListener(player -> hear(player, heard, "login"));
		world.addLogoutListener(player -> {
			fail(player, "logout");
			return true;
		});
		world.addLogoutListener(player -> hear(player, heard, "logout"));
		world.getAreaMap().addListener((player, left, entered) -> fail(player, "area"));
		world.getAreaMap().addListener((player, left, entered) -> hear(player, heard, "area"));

		EmbeddedClient bystander = logIn("bystander", 3222, 3222);
		EmbeddedClient client = new EmbeddedClient(context, "unlucky");
		Player player = client.enter();
		pulse(1);
		player.teleport(new Position(3100, 3600)); // the Wilderness is an area
		pulse(1);
		assertEquals(List.of("login", "area"), heard);

		player.startAction(new Action<Player>(1, false, player) {

			@Override
			public void execute() {

			}

			@Override
			public void stop() {
				throw new NoSuchMethodError("stopping, for this test");
			}

		});
		player.getInterfaceSet().openWindow(() -> hear(player, heard, "window"), 1908);
		client.disconnect();
		bystander.send(new CommandEvent("item " + COINS + " 5"));
		pulse(1);
		assertNull(client.player(), "they have left");
		assertEquals(List.of("login", "area", "logout", "window", "area"), heard);
		assertEquals(5, bystander.player().getInventory().getAmount(COINS), "the game goes on");
	}

	/**
	 * Tests plugins whose listeners not only fail but cannot even be described
	 * in the log: the game's clock runs on, and the player leaves.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testFailingBeyondDescription() throws InterruptedException {
		World world = World.getWorld();
		world.addLoginListener(new LoginListener() {

			@Override
			public void playerLoggedIn(Player player) {
				fail(player, "login");
			}

			@Override
			public String toString() {
				throw new NoSuchMethodError("description, for this test");
			}

		});
		world.addLogoutListener(new LogoutListener() {

			@Override
			public boolean mayLogOut(Player player) {
				fail(player, "logout");
				return true;
			}

			@Override
			public String toString() {
				throw new NoSuchMethodError("description, for this test");
			}

		});

		EmbeddedClient client = new EmbeddedClient(context, "unlucky2");
		client.enter();
		long tick = world.getTick();
		pulse(1);
		client.disconnect();
		pulse(3);
		assertEquals(tick + 4, world.getTick(), "the clock runs on");
		assertNull(client.player(), "they have left");
	}

	/**
	 * Tests a player whose client nothing can be sent to, which fails at every
	 * part of a tick that has to do with it. It is first in every list there
	 * is. Nobody else notices: what they send is handled, what they are sent
	 * arrives, and they are saved, tick after tick.
	 * @throws Exception if the bystander's save cannot be read.
	 */
	@Test
	public void testHopelessClient() throws Exception {
		Release mute = new Release(317, PacketMetaDataGroup.createFromArray(new int[256])) {

			@Override
			@SuppressWarnings("unchecked")
			public <E extends Event> EventEncoder<E> getEventEncoder(Class<E> type) {
				throw new NoSuchMethodError("encoding, for this test");
			}

		};
		EmbeddedChannel broken = new EmbeddedChannel() {

			@Override
			public Channel flush() {
				throw new NoSuchMethodError("flushing, for this test");
			}

		};
		World world = World.getWorld();
		Player hopeless = new Player(new PlayerCredentials("hopeless", "pw", 0, 0), new Position(3222, 3222));
		ServerContext context = new ServerContext(mute, TestServer.context.getConfig(), new ServiceManager(new Service[0]));
		hopeless.setSession(new GameSession(broken, context, hopeless), false);
		assertEquals(RegistrationStatus.OK, game.registerPlayer(hopeless, () -> { }));
		List<String> welcomed = new ArrayList<>();
		world.addLoginListener(welcome -> welcomed.add(welcome.getName()));
		EmbeddedClient client = new EmbeddedClient(TestServer.context, "luckier");
		Player player = client.enter();
		try {
			assertTrue(hopeless.getIndex() < player.getIndex(), "the hopeless one is first");
			long tick = world.getTick();
			pulse(1);
			assertEquals(List.of("hopeless", "luckier"), welcomed, "the login hooks are called for both");
			for (int i = 1; i <= 3; i++) {
				int flushes = client.flushes();
				client.send(new CommandEvent("item " + COINS + " 5"));
				pulse(1);
				assertEquals(5 * i, player.getInventory().getAmount(COINS), "on tick " + i);
				assertEquals(flushes + 1, client.flushes(), "what they are sent goes out, on tick " + i);
			}
			assertEquals(tick + 4, world.getTick(), "the clock runs on");

			player.requestSave();
			pulse(1);
			assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
				while (!Files.exists(saves.resolve("luckier.dat"))) {
					Thread.sleep(10);
				}
			}, "saved");
		} finally {
			game.unregisterPlayer(hopeless);
			pulse(1);
		}
		assertFalse(hopeless.isActive(), "the hopeless one can leave");
	}

	/**
	 * Fails, if it is for an unlucky player.
	 * @param player The player.
	 * @param where What is failing.
	 */
	private static void fail(Player player, String where) {
		if (player.getName().startsWith("unlucky")) {
			throw new NoSuchMethodError(where + ", for this test");
		}
	}

	/**
	 * Notes something heard about an unlucky player.
	 * @param player The player.
	 * @param heard The notes.
	 * @param what What was heard.
	 * @return {@code true}.
	 */
	private static boolean hear(Player player, List<String> heard, String what) {
		if (player.getName().startsWith("unlucky")) {
			heard.add(what);
		}
		return true;
	}

	/**
	 * Tests that drained stats recover one level a minute, and that Prayer
	 * points do not come back without an altar.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testRecovery() throws InterruptedException {
		Player player = logIn("tired", 3222, 3222).player();
		double experience = SkillSet.getExperienceForLevel(50);
		player.getSkillSet().setSkill(Skill.ATTACK, new Skill(experience, 10, 50));
		player.getSkillSet().setSkill(Skill.PRAYER, new Skill(experience, 10, 50));
		pulse(500);
		assertEquals(15, player.getSkillSet().getSkill(Skill.ATTACK).getCurrentLevel(), "after five minutes");
		assertEquals(10, player.getSkillSet().getSkill(Skill.PRAYER).getCurrentLevel());
	}

	/**
	 * Tests that players can only fight in the Wilderness, as the server is
	 * installed: "Attack" is on the menu only there, choosing it anywhere else
	 * is refused, and a fight is over when one of them runs out.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testFightsOnlyInTheWilderness() throws InterruptedException {
		EmbeddedClient attacker = logIn("hunter", 3100, 3515);
		EmbeddedClient victim = logIn("hunted", 3101, 3515);
		assertEquals(Map.of(), attacker.options());
		attacker.send(new PlayerActionEvent(1, victim.player().getIndex())); // a client that has it anyway
		pulse(1);
		assertNull(attacker.player().getAction());
		assertTrue(attacker.messages().contains("You can't attack players outside the Wilderness."), attacker.messages().toString());

		attacker.player().teleport(new Position(3100, 3520));
		victim.player().teleport(new Position(3101, 3520));
		pulse(1);
		assertEquals(Map.of(1, "Attack"), attacker.options());
		attacker.send(new PlayerActionEvent(1, victim.player().getIndex()));
		pulse(3);
		assertNotNull(attacker.player().getAction());

		victim.send(new WalkEvent(new Position[] { new Position(3101, 3517) }, false));
		pulse(3);
		assertEquals(Map.of(), victim.options());
		assertNull(attacker.player().getAction());
		assertTrue(attacker.messages().contains("That player is not in the Wilderness."), attacker.messages().toString());
		pulse(3);
		assertNull(victim.player().getAction(), "nor do they fight back from outside");
	}

	/**
	 * Tests the warning on the way into the Wilderness, from Edgeville's bank:
	 * walking in stops at the edge until its window is closed and its question
	 * answered, and "don't warn me again" is remembered.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testWildernessWarning() throws InterruptedException {
		EmbeddedClient client = logIn("wanderer", 3087, 3517);
		Player player = client.player();
		WalkEvent north = new WalkEvent(new Position[] { new Position(3087, 3518), new Position(3087, 3522) }, false);
		client.send(north);
		pulse(5);
		assertEquals(new Position(3087, 3519), player.getPosition());
		assertTrue(player.getInterfaceSet().contains(1908));
		client.send(new ClosedInterfaceEvent());
		pulse(1);
		assertTrue(player.getInterfaceSet().contains(2469));
		client.send(new ButtonEvent(2473)); // no
		pulse(2);
		assertFalse(player.getInterfaceSet().isOpen());
		assertEquals(new Position(3087, 3519), player.getPosition());

		client.send(new WalkEvent(new Position[] { new Position(3087, 3522) }, false));
		pulse(1);
		client.send(new ClosedInterfaceEvent());
		pulse(1);
		client.send(new ButtonEvent(2472)); // yes, and don't warn me again
		pulse(4);
		assertEquals(new Position(3087, 3522), player.getPosition());

		player.teleport(new Position(3087, 3517));
		pulse(1);
		client.disconnect();
		pulse(1);
		client = comeBack("wanderer");
		player = client.enter();
		client.send(north);
		pulse(7);
		assertEquals(new Position(3087, 3522), player.getPosition(), "not warned again");
		client.disconnect();
		pulse(1);
	}

	/**
	 * Tests that an administrator's {@code ::tele} into the Wilderness is
	 * warned about too.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testTeleCommandWarning() throws InterruptedException {
		EmbeddedClient client = logIn("overseer", 3087, 3500);
		Player player = client.player();
		player.setPrivilegeLevel(Player.PrivilegeLevel.ADMINISTRATOR);
		client.send(new CommandEvent("tele 3100 3600"));
		pulse(1);
		assertEquals(new Position(3087, 3500), player.getPosition());
		assertTrue(player.getInterfaceSet().contains(1908));
		client.send(new ClosedInterfaceEvent());
		pulse(1);
		client.send(new ButtonEvent(2471)); // yes
		pulse(1);
		assertEquals(new Position(3100, 3600), player.getPosition());
		client.send(new CommandEvent("tele 3087 3500"));
		pulse(1);
		assertEquals(new Position(3087, 3500), player.getPosition());
		client.disconnect();
		pulse(1);
	}

	/**
	 * Tests that neither the logout button nor closing the client is a way
	 * out of a fight, and that both work once it is over.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testNoLoggingOutOfFights() throws InterruptedException {
		EmbeddedClient attacker = logIn("attacker", 3100, 3520);
		EmbeddedClient victim = logIn("victim", 3101, 3520);
		Player prey = victim.player();
		for (Player fighter : new Player[] { attacker.player(), prey }) {
			fighter.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.getExperienceForLevel(99), 99, 99));
		}

		attacker.send(new PlayerActionEvent(1, prey.getIndex()));
		pulse(4);
		assertNotNull(attacker.player().getAction(), "fighting");

		attacker.send(new ButtonEvent(LOGOUT));
		pulse(1);
		assertTrue(attacker.isConnected());
		assertTrue(attacker.messages().contains("You can't log out until 10 seconds after the end of combat."),
				attacker.messages().toString());

		victim.disconnect();
		pulse(10);
		assertSame(prey, victim.player(), "still there to be fought");

		attacker.player().stopAction();
		prey.stopAction();
		pulse(20);
		assertNull(victim.player(), "gone, ten seconds after the last blow");

		attacker.send(new ButtonEvent(LOGOUT));
		pulse(2);
		assertFalse(attacker.isConnected());
		assertNull(attacker.player());
	}

	/**
	 * Tests a death: the attacker is skulled, nothing the victim sends whilst
	 * dying saves their items, all but the three most valuable land for the
	 * killer to take, the one that cannot be traded stays the victim's, and
	 * the victim is saved without them at once. Then that the killer comes
	 * back still skulled.
	 * @throws Exception if the thread is interrupted or a save cannot be read.
	 */
	@Test
	public void testDying() throws Exception {
		EmbeddedClient killerClient = logIn("slayer", 3100, 3520);
		EmbeddedClient victimClient = logIn("prey", 3101, 3520);
		Player killer = killerClient.player(), victim = victimClient.player();
		// boosted, not a higher level: the Wilderness's edge is for equals
		killer.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.getExperienceForLevel(10), 99, 10));
		victim.getInventory().add(COINS, 1000);
		victim.getInventory().add(KITESHIELD, 1);
		victim.getInventory().add(PLATEBODY, 1);
		victim.getEquipment().set(EquipmentConstants.WEAPON, new Item(WHIP));
		victim.getEquipment().set(EquipmentConstants.HAT, new Item(DRAGON_HELM));
		victim.getEquipment().set(EquipmentConstants.CAPE, new Item(FIRE_CAPE));

		int pulses = 0;
		while (!victim.isDead()) {
			victim.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.getExperienceForLevel(10), 1, 10));
			if (killer.getAction() == null) {
				killerClient.send(new PlayerActionEvent(1, victim.getIndex()));
			}
			pulse(1);
			assertTrue(pulses++ < 500, "no hit in 500 ticks");
		}
		assertTrue(killer.isSkulled());
		assertFalse(victim.isSkulled());
		assertTrue(killerClient.messages().contains("You have defeated prey!"), killerClient.messages().toString());

		Position place = victim.getPosition();
		GroundItems ground = World.getWorld().getGroundItems();
		victimClient.send(new ItemOptionEvent(DropItemEventHandler.DROP_OPTION, SynchronizationInventoryListener.INVENTORY_ID, KITESHIELD, 1));
		victimClient.send(new CommandEvent("bank"));
		victimClient.send(new CommandEvent("item " + COINS + " 5"));
		victimClient.send(new ButtonEvent(LOGOUT));
		pulse(4);
		assertTrue(victim.isDead());
		assertEquals(3, victim.getInventory().size());
		assertEquals(1000, victim.getInventory().getAmount(COINS));
		assertFalse(victim.getInterfaceSet().contains(BankConstants.BANK_WINDOW_ID));
		assertEquals(List.of(), ground.getItems(place));
		assertTrue(victimClient.isConnected());

		pulse(1);
		assertFalse(victim.isDead());
		assertTrue(victimClient.messages().contains("Oh dear, you are dead!"));
		assertEquals(GameConstants.HOME, victim.getPosition());
		assertEquals(0, victim.getEquipment().size());
		Set<Integer> kept = new HashSet<>();
		for (Item item : victim.getInventory().getItems()) {
			if (item != null) {
				kept.add(item.getId());
			}
		}
		assertEquals(Set.of(WHIP, DRAGON_HELM, PLATEBODY), kept);
		Map<Integer, Long> owners = new HashMap<>();
		ground.getItems(place).forEach(item -> owners.put(item.getId(), item.getOwner()));
		long theKillers = killer.getEncodedName();
		assertEquals(Map.of(BONES, theKillers, COINS, theKillers, KITESHIELD, theKillers, FIRE_CAPE, victim.getEncodedName()), owners);

		killerClient.send(new WalkEvent(new Position[] { place }, false));
		killerClient.send(new PickupItemEvent(COINS, place.getX(), place.getY()));
		pulse(3);
		assertEquals(1000, killer.getInventory().getAmount(COINS));

		Inventory saved = null;
		for (int tries = 0; tries < 500 && (saved == null || saved.size() != 3); tries++) {
			Thread.sleep(10); // another thread writes it
			Player loaded = new BinaryPlayerLoader(saves).loadPlayer(new PlayerCredentials("prey", "password", 0, 0)).getPlayer();
			saved = loaded == null ? null : loaded.getInventory();
		}
		assertNotNull(saved, "saved at once");
		assertEquals(3, saved.size());
		assertFalse(saved.contains(COINS));

		killerClient.disconnect();
		pulse(20);
		assertNull(killerClient.player());
		Player back = comeBack("slayer").enter();
		pulse(1);
		assertTrue(back.isSkulled());
		int left = ((Number) back.getAttribute("combat.skull_ticks_left")).intValue();
		assertTrue(left > 1000 && left < 2000, left + " ticks left");
	}

	/**
	 * Tests that a player whose client has gone is not let go whilst dying
	 * when their time is up, as they would keep all they are about to lose,
	 * and that one who never respawns is not kept for ever.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testNoLeavingWhilstDying() throws InterruptedException {
		EmbeddedClient client = logIn("quitter", 3150, 3520);
		Player player = client.player();
		player.setAttribute("combat.last_combat_tick", World.getWorld().getTick() + 1000); // fighting all the while
		client.disconnect();
		pulse(98);
		assertSame(player, client.player());
		player.setAttribute("combat.dying", true); // and never respawning
		player.getSkillSet().setSkill(Skill.HITPOINTS, new Skill(SkillSet.getExperienceForLevel(10), 0, 10));
		pulse(15);
		assertSame(player, client.player(), "still dying");
		pulse(10);
		assertNull(client.player());
	}

	/**
	 * Logs a player who has just left back in, once their save is written.
	 * @param name Their name.
	 * @return Their client, let in but not in the world yet.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	private static EmbeddedClient comeBack(String name) throws InterruptedException {
		EmbeddedClient client;
		do {
			client = new EmbeddedClient(context, name);
			while (client.player() == null && !client.isAnswered()) {
				Thread.sleep(1);
			}
		} while (client.player() == null);
		return client;
	}

	/**
	 * Tests that a player who has been in the world comes back with what they
	 * had, plugins' attributes included.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testComingBack() throws InterruptedException {
		EmbeddedClient client = logIn("returning", 3210, 3210);
		client.player().getInventory().set(5, new Item(COINS, 3));
		client.player().setAttribute("combat.special_energy", 30);
		client.disconnect();
		pulse(1);

		Player player = comeBack("returning").enter();
		assertEquals(3, player.getInventory().get(5).getAmount());
		assertEquals(30, ((Number) player.getAttribute("combat.special_energy")).intValue());
		assertEquals(new Position(3210, 3210), player.getPosition());
	}

}
