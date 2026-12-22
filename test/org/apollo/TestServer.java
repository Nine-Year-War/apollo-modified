package org.apollo;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.game.GameService;
import org.apollo.game.event.handler.impl.DropItemEventHandler;
import org.apollo.game.event.impl.ButtonEvent;
import org.apollo.game.event.impl.CommandEvent;
import org.apollo.game.event.impl.ItemOptionEvent;
import org.apollo.game.event.impl.PickupItemEvent;
import org.apollo.game.event.impl.PlayerActionEvent;
import org.apollo.game.event.impl.SecondObjectActionEvent;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Skill;
import org.apollo.game.model.SkillSet;
import org.apollo.game.model.World;
import org.apollo.game.model.inter.bank.BankConstants;
import org.apollo.game.model.inv.SynchronizationInventoryListener;
import org.apollo.game.model.obj.StaticObject;
import org.apollo.game.model.region.Region;
import org.apollo.io.player.impl.BinaryPlayerLoader;
import org.apollo.io.player.impl.BinaryPlayerSaver;
import org.apollo.login.LoginService;
import org.apollo.net.release.r317.Release317;
import org.apollo.util.plugin.PluginContext;
import org.apollo.util.plugin.PluginManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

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
	 * The bank booths' id.
	 */
	private static final int BANK_BOOTH = 2213;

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
		context = new ServerContext(new Release317(), new ServerConfig(317, 377, 1, 2, 3, null), new ServiceManager(game, login));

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
	 * Tests that neither the logout button nor closing the client is a way
	 * out of a fight, and that both work once it is over.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testNoLoggingOutOfFights() throws InterruptedException {
		EmbeddedClient attacker = logIn("attacker", 3100, 3500);
		EmbeddedClient victim = logIn("victim", 3101, 3500);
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

		EmbeddedClient again;
		do { // until the save has been written
			again = new EmbeddedClient(context, "returning");
			while (again.player() == null && !again.isAnswered()) {
				Thread.sleep(1);
			}
		} while (again.player() == null);
		Player player = again.enter();
		assertEquals(3, player.getInventory().get(5).getAmount());
		assertEquals(30, ((Number) player.getAttribute("combat.special_energy")).intValue());
		assertEquals(new Position(3210, 3210), player.getPosition());
	}

}
