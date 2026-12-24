package org.apollo;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.apollo.game.GameConstants;
import org.apollo.game.GameService;
import org.apollo.game.event.handler.impl.DropItemEventHandler;
import org.apollo.game.event.impl.CommandEvent;
import org.apollo.game.event.impl.ItemOptionEvent;
import org.apollo.game.model.inter.InterfaceListener;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.inv.SynchronizationInventoryListener;
import org.apollo.game.model.region.GroundItem;
import org.apollo.io.player.PlayerSave;
import org.apollo.io.player.PlayerSaver;
import org.apollo.io.player.impl.BinaryPlayerLoader;
import org.apollo.io.player.impl.BinaryPlayerSaver;
import org.apollo.login.LoginService;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.net.release.r317.Release317;
import org.apollo.security.PasswordHash;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Logs players in and out through the real sessions, login service and game
 * service, one pulse at a time, with their saves in a temporary directory:
 * nothing they own may be lost, or be in two places, however they leave.
 */
@Timeout(60)
public final class TestPlayerSaving {

	/**
	 * Where these players' saves are kept.
	 */
	@TempDir
	Path saves;

	/**
	 * The coins' id, and how many of them a player has.
	 */
	private static final int COINS = 995, AMOUNT = 1000;

	/**
	 * Where new players start.
	 */
	private static final Position START = GameConstants.HOME;

	/**
	 * The saver, which can be held up or made to fail.
	 */
	private final TestSaver saver = new TestSaver();

	/**
	 * The services.
	 */
	private GameService game;
	private LoginService login;
	private ServerContext context;

	/**
	 * Saves to the temporary directory.
	 */
	private final class TestSaver implements PlayerSaver {

		/**
		 * Lets writes through: they wait for it.
		 */
		private volatile CountDownLatch gate = new CountDownLatch(0);

		/**
		 * How many of the next writes fail.
		 */
		private volatile int failures;

		/**
		 * The name of a player who cannot be copied, or {@code null}.
		 */
		private volatile String broken;

		/**
		 * The names whose saves were written, in order.
		 */
		private final List<String> written = new CopyOnWriteArrayList<>();

		@Override
		public PlayerSave capture(Player player) throws Exception {
			PlayerSave save = new BinaryPlayerSaver(saves).capture(player);
			String name = player.getName();
			if (name.equals(broken)) {
				throw new NoSuchMethodError("for this test");
			}
			return () -> {
				gate.await();
				if (failures > 0) {
					failures--;
					throw new IOException("a full disk, for this test");
				}
				save.write();
				written.add(name);
			};
		}

	}

	/**
	 * Starts the services, without the clock: the tests make the pulses.
	 */
	@BeforeEach
	public void start() throws Exception {
		ItemDefinition[] items = new ItemDefinition[COINS + 1];
		for (int id = 0; id < items.length; id++) {
			items[id] = new ItemDefinition(id);
		}
		items[COINS].setStackable(true);
		ItemDefinition.init(items);

		game = new GameService();
		login = new LoginService(new BinaryPlayerLoader(saves), saver);
		context = new ServerContext(new Release317(), new ServerConfig(317, 377, 1, 2, 3, 0, null), new ServiceManager(game, login));
		login.start();
	}

	/**
	 * Takes everyone out of the world again.
	 */
	@AfterEach
	public void stop() {
		saver.gate.countDown();
		context.getServiceManager().stopAll();
		World.getWorld().getGroundItems().clear();
		World.getWorld().getRegionRepository().clear();
		ItemDefinition.init(new ItemDefinition[0]);
	}

	/**
	 * Gets the player in the world with a name.
	 * @param name The name.
	 * @return The player, or {@code null}.
	 */
	private Player online(String name) {
		synchronized (game) {
			return World.getWorld().getPlayer(name);
		}
	}

	/**
	 * Logs a player in, waiting for the save of their last logout.
	 * @param name Their name.
	 * @return Their client.
	 */
	private EmbeddedClient logIn(String name) throws InterruptedException {
		return logIn(name, false);
	}

	/**
	 * Logs in, trying again as long as the player's name is claimed.
	 * @param name The player's name.
	 * @param reconnecting Whether the client does so by itself.
	 * @return Their client.
	 */
	private EmbeddedClient logIn(String name, boolean reconnecting) throws InterruptedException {
		while (true) {
			EmbeddedClient client = new EmbeddedClient(context, name, "password", reconnecting);
			while (online(name) == null && !client.isAnswered()) {
				Thread.sleep(1);
			}
			if (online(name) != null) {
				client.enter();
				return client;
			}
			assertEquals(reconnecting ? LoginConstants.STATUS_DELAY : LoginConstants.STATUS_ACCOUNT_ONLINE, client.answer());
		}
	}

	/**
	 * Gets the coins on the ground where new players start.
	 * @return The amount.
	 */
	private static int onGround() {
		int amount = 0;
		for (GroundItem item : World.getWorld().getGroundItems().getItems(START)) {
			amount += item.getAmount();
		}
		return amount;
	}

	/**
	 * What a player has when they leave is what they have when they come back,
	 * whichever way they spell their name.
	 */
	@Test
	public void testLogOutAndIn() throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, "Mod Ash");
		Player player = client.enter();
		assertTrue(World.getWorld().isPlayerOnline("MOD ASH"));
		player.getInventory().set(3, new Item(COINS, AMOUNT));
		player.getBank().set(351, new Item(COINS, 7));

		client.disconnect();
		game.pulse();
		assertFalse(World.getWorld().isPlayerOnline("mod_ash"));
		assertFalse(player.isActive());

		logIn("mod_ash");
		Player returned = online("mod ash");
		assertNotSame(player, returned);
		assertEquals(AMOUNT, returned.getInventory().get(3).getAmount());
		assertEquals(7, returned.getBank().get(351).getAmount());
	}

	/**
	 * A drop sent just before leaving happens or does not: the coins are never
	 * both saved and on the ground.
	 */
	@Test
	public void testNoCoinsAreMadeByLoggingOut() throws InterruptedException {
		World.getWorld().getRegionRepository().createSquare(START.getX() >> 6, START.getY() >> 6);
		ItemOptionEvent drop = new ItemOptionEvent(DropItemEventHandler.DROP_OPTION, SynchronizationInventoryListener.INVENTORY_ID, COINS, 0);

		for (int round = 0; round < 50; round++) {
			String name = "dropper" + round;
			EmbeddedClient client = new EmbeddedClient(context, name);
			Player player = client.enter();
			player.getInventory().set(0, new Item(COINS, AMOUNT));

			// whether the drop is handled in the pulse before the logout or not
			boolean pulse = round % 2 == 0;
			client.send(drop);
			if (pulse) {
				game.pulse();
				assertEquals(AMOUNT, onGround(), "the drop did not work");
			}
			client.disconnect();
			game.pulse();

			logIn(name);
			assertEquals(AMOUNT, online(name).getInventory().getAmount(COINS) + onGround(), "round " + round);
			for (GroundItem item : List.copyOf(World.getWorld().getGroundItems().getItems(START))) {
				World.getWorld().getGroundItems().remove(item);
			}
		}
	}

	/**
	 * Nobody can log in as a player whose last save is still on its way: they
	 * would come back with what they had before it.
	 */
	@Test
	public void testNameIsClaimedUntilTheSaveIsWritten() throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, "claimed");
		Player player = client.enter();
		assertEquals(LoginConstants.STATUS_ACCOUNT_ONLINE, new EmbeddedClient(context, "claimed").answer(), "logged in twice");

		player.getInventory().set(0, new Item(COINS, AMOUNT));
		saver.gate = new CountDownLatch(1);
		client.disconnect();
		game.pulse();
		assertNull(online("claimed"));
		assertEquals(LoginConstants.STATUS_ACCOUNT_ONLINE, new EmbeddedClient(context, "Claimed").answer(), "the save is not written yet");

		saver.gate.countDown();
		logIn("claimed");
		assertEquals(AMOUNT, online("claimed").getInventory().getAmount(COINS));
	}

	/**
	 * A client that lost its connection logs in again by itself, often before
	 * the server has noticed that the old connection is gone. It is told to
	 * wait and try again, not that its player is already logged in, which
	 * would throw them out to the title screen.
	 */
	@Test
	public void testReconnectingClientIsToldToWait() throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, "dropped");
		Player player = client.enter();
		assertEquals(LoginConstants.STATUS_DELAY, reconnect("dropped").answer(), "still in the world");
		assertEquals(LoginConstants.STATUS_ACCOUNT_ONLINE, new EmbeddedClient(context, "dropped").answer(), "not a reconnection");
		assertSame(player, online("dropped"));

		player.getInventory().set(0, new Item(COINS, AMOUNT));
		saver.gate = new CountDownLatch(1);
		client.disconnect();
		game.pulse();
		assertNull(online("dropped"));
		assertEquals(LoginConstants.STATUS_DELAY, reconnect("dropped").answer(), "the save is not written yet");

		saver.gate.countDown();
		logIn("dropped", true);
		assertEquals(AMOUNT, online("dropped").getInventory().getAmount(COINS));
	}

	/**
	 * Reconnecting is no way round a password.
	 */
	@Test
	public void testReconnectingNeedsThePassword() throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, "guarded");
		client.enter();
		client.disconnect();
		int answer;
		do {
			game.pulse();
			answer = new EmbeddedClient(context, "guarded", "guess", true).answer();
		} while (answer == LoginConstants.STATUS_DELAY);
		assertEquals(LoginConstants.STATUS_INVALID_CREDENTIALS, answer);
	}

	/**
	 * Logs in again as a client that lost its connection does.
	 * @param name The player's name.
	 * @return The new client.
	 */
	private EmbeddedClient reconnect(String name) {
		return new EmbeddedClient(context, name, "password", true);
	}

	/**
	 * Names that could be confused with another player's, or with no name at
	 * all, are refused, and so is a wrong password, which leaves the name free.
	 */
	@Test
	public void testRefusedLogins() throws InterruptedException {
		for (String name : new String[] { "", " ", "_", "bob ", " bob", "bob_", "b\u00e9b", "../x" }) {
			assertEquals(LoginConstants.STATUS_INVALID_CREDENTIALS, new EmbeddedClient(context, name).answer(), "'" + name + "'");
		}

		EmbeddedClient client = new EmbeddedClient(context, "bob");
		client.enter();
		client.disconnect();
		game.pulse();
		waitUntilWritten(1);

		int answer;
		do { // the name is free a moment after the save is written
			answer = new EmbeddedClient(context, "bob", "guess").answer();
		} while (answer == LoginConstants.STATUS_ACCOUNT_ONLINE);
		assertEquals(LoginConstants.STATUS_INVALID_CREDENTIALS, answer);
		logIn("bob");
	}

	/**
	 * Loads a player as the login service does.
	 * @param name Their name.
	 * @param password The password to try.
	 * @return The player, or {@code null} if that is not their password.
	 * @throws Exception if the save cannot be read.
	 */
	private Player load(String name, String password) throws Exception {
		return new BinaryPlayerLoader(saves).loadPlayer(new PlayerCredentials(name, password, 0, 0)).getPlayer();
	}

	/**
	 * Waits for a number of saves to have been written.
	 * @param count The number.
	 */
	private void waitUntilWritten(int count) throws InterruptedException {
		while (saver.written.size() < count) {
			Thread.sleep(1);
		}
	}

	/**
	 * A save that fails is tried again, and one that keeps failing leaves the
	 * last one as it was.
	 */
	@Test
	public void testFailedSaves() throws Exception {
		EmbeddedClient client = new EmbeddedClient(context, "unlucky");
		client.enter().getInventory().set(0, new Item(COINS, AMOUNT));
		saver.failures = 2;
		client.disconnect();
		game.pulse();
		waitUntilWritten(1);

		client = logIn("unlucky");
		Player player = online("unlucky");
		assertEquals(AMOUNT, player.getInventory().getAmount(COINS));

		player.getInventory().set(0, new Item(COINS, 1));
		saver.failures = 3;
		client.disconnect();
		game.pulse();
		logIn("unlucky");
		assertEquals(AMOUNT, online("unlucky").getInventory().getAmount(COINS));
	}

	/**
	 * A player who cannot be saved, however badly it fails, costs nobody else
	 * their save, and can log in again.
	 */
	@Test
	public void testFailingCopy() throws Exception {
		saver.broken = "broken";
		EmbeddedClient client = logIn("broken"), other = logIn("other");
		online("other").getInventory().set(0, new Item(COINS, AMOUNT));
		client.disconnect();
		other.disconnect();
		game.pulse();
		waitUntilWritten(1);
		assertEquals(List.of("other"), saver.written);
		logIn("broken");
		logIn("other");
		assertEquals(AMOUNT, online("other").getInventory().getAmount(COINS));
	}

	/**
	 * A save that cannot be finished never damages the one it was to replace,
	 * and no temporary files are left once one can be.
	 */
	@Test
	public void testSavesAreWrittenWhole() throws Exception {
		Player player = new Player(new PlayerCredentials("whole", "password", 0, 0), START);
		player.setPasswordHash(PasswordHash.of("password"));
		player.getInventory().set(0, new Item(COINS, AMOUNT));
		new BinaryPlayerSaver(saves).capture(player).write();
		Path file = saves.resolve("whole.dat");
		byte[] before = Files.readAllBytes(file);

		Path temporary = saves.resolve("whole.dat.tmp");
		Files.createDirectory(temporary); // in the way
		player.getInventory().set(0, null);
		PlayerSave save = new BinaryPlayerSaver(saves).capture(player);
		assertThrows(IOException.class, save::write);
		assertArrayEquals(before, Files.readAllBytes(file));

		Files.delete(temporary);
		player.getInventory().set(0, new Item(COINS, 5)); // after the capture: not in it
		save.write();
		assertFalse(Files.exists(temporary));
		assertEquals(0, load("whole", "password").getInventory().getAmount(COINS));
	}

	/**
	 * A player whose client went away stays whilst a listener says so, but not
	 * for ever, and leaves only once.
	 */
	@Test
	public void testLogoutListener() throws InterruptedException {
		boolean[] held = { true };
		Player[] who = new Player[1];
		World.getWorld().addLogoutListener(player -> player != who[0] || !held[0]);

		EmbeddedClient client = new EmbeddedClient(context, "fighter");
		who[0] = client.enter();
		client.disconnect();
		game.unregisterPlayer(who[0]); // noticed twice
		for (int i = 0; i < 5; i++) {
			game.pulse();
		}
		assertSame(who[0], online("fighter"));
		held[0] = false;
		game.pulse();
		assertNull(online("fighter"));
		waitUntilWritten(1);

		held[0] = true;
		client = logIn("fighter");
		who[0] = online("fighter");
		client.disconnect();
		int pulses = 0;
		while (online("fighter") != null) {
			game.pulse();
			pulses++;
		}
		assertEquals(101, pulses, "how long they were kept");
		waitUntilWritten(2);
		game.pulse();
		assertEquals(List.of("fighter", "fighter"), saver.written);
		who[0] = null;
	}

	/**
	 * Leaving closes the window that was open first, so that whatever it holds
	 * is given back before the save.
	 */
	@Test
	public void testWindowsCloseBeforeTheSave() throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, "trader");
		Player player = client.enter();
		InterfaceListener returnsItems = () -> player.getInventory().add(new Item(COINS, AMOUNT));
		player.getInterfaceSet().openWindow(returnsItems, 1);
		client.disconnect();
		game.pulse();

		logIn("trader");
		assertEquals(AMOUNT, online("trader").getInventory().getAmount(COINS));
	}

	/**
	 * Everyone is saved every so often, and when the server stops.
	 */
	@Test
	public void testAutosaveAndStop() throws Exception {
		Player one = new EmbeddedClient(context, "one").enter();
		Player two = new EmbeddedClient(context, "two").enter();
		one.getInventory().set(0, new Item(COINS, AMOUNT));

		long start = World.getWorld().getTick();
		do {
			game.pulse();
		} while (World.getWorld().getTick() % 500 != 0);
		assertTrue(World.getWorld().getTick() - start <= 500);
		waitUntilWritten(2);
		assertNotNull(online("one"), "saving is not leaving");

		one.getInventory().set(0, new Item(COINS, 1));
		two.getInventory().set(0, new Item(COINS, 2));
		context.getServiceManager().stopAll();
		assertEquals(4, saver.written.size(), "stopping waits for the saves");
		assertEquals(0, World.getWorld().getPlayerRepository().size());
		for (Player player : List.of(one, two)) {
			assertEquals(player == one ? 1 : 2, load(player.getName(), "password").getInventory().getAmount(COINS));
		}
	}

	/**
	 * Lets a player in, and waits for them to have been greeted.
	 * @param client The client.
	 * @return The client.
	 */
	private EmbeddedClient greeted(EmbeddedClient client) throws InterruptedException {
		client.enter();
		game.pulse();
		assertEquals(List.of("Welcome to RuneScape."), client.messages());
		client.messages().clear();
		return client;
	}

	/**
	 * Waits for the server to say something.
	 * @param client Who to.
	 * @return What it says.
	 */
	private String hear(EmbeddedClient client) throws InterruptedException {
		for (int i = 0; i < 1000 && client.messages().isEmpty(); i++) {
			game.pulse();
			Thread.sleep(1);
		}
		assertEquals(1, client.messages().size(), client.messages().toString());
		return client.messages().removeFirst();
	}

	/**
	 * Sends a command, and waits for what the server has to say about it.
	 * @param client Who sends it.
	 * @param command The command.
	 * @return The message.
	 */
	private String say(EmbeddedClient client, String command) throws InterruptedException {
		client.send(new CommandEvent(command));
		return hear(client);
	}

	/**
	 * Waits for a player to be saved with a password. Without pulses, so it is
	 * not the save everyone gets every few minutes.
	 * @param name Their name.
	 * @param password The password.
	 */
	private void waitForPassword(String name, String password) throws Exception {
		for (int i = 0; i < 100; i++) {
			if (Files.exists(saves.resolve(name + ".dat")) && load(name, password) != null) {
				return;
			}
			Thread.sleep(5);
		}
		fail(name + " was not saved with the password " + password);
	}

	/**
	 * Lets the time pass that must between two tries at changing a password.
	 */
	private void waitForAnotherTry() {
		for (int i = 0; i < 10; i++) {
			game.pulse();
		}
	}

	/**
	 * A new password is the one that works from then on, and is saved at once.
	 */
	@Test
	public void testChangePassword() throws Exception {
		EmbeddedClient client = greeted(new EmbeddedClient(context, "changer"));
		assertEquals("Your password has been changed.", say(client, "changepassword password Tr0ub4dor&3"));
		waitForPassword("changer", "Tr0ub4dor&3");
		assertNull(load("changer", "password"));

		waitForAnotherTry();
		assertEquals("That isn't your current password.", say(client, "changepassword password another1"));
		waitForAnotherTry();
		assertEquals("Your password has been changed.", say(client, "ChangePassword  tr0ub4dor&3  another1 "));
		waitForPassword("changer", "another1");
	}

	/**
	 * A password that was made on the login screen may have spaces in it: all
	 * but the last word is the one they have.
	 */
	@Test
	public void testChangePasswordWithSpaces() throws Exception {
		EmbeddedClient client = greeted(new EmbeddedClient(context, "spacious", "a few words"));
		assertEquals("That isn't your current password.", say(client, "changepassword words password1"));
		waitForAnotherTry();
		assertEquals("Your password has been changed.", say(client, "changepassword a few words password1"));
	}

	/**
	 * A password that could not be typed on the login screen would shut its
	 * player out for good, so it is refused, as is one that is too easy.
	 */
	@Test
	public void testBadNewPasswords() throws Exception {
		EmbeddedClient client = greeted(new EmbeddedClient(context, "careless"));
		for (String command : new String[] { "changepassword", "changepassword password", "changepassword   password  " }) {
			assertEquals("Syntax: ::changepassword [current password] [new password]", say(client, command));
		}
		for (String password : new String[] { "four", "x".repeat(21) }) {
			assertEquals("Your new password must be 5 to 20 characters long.", say(client, "changepassword password " + password));
		}
		for (String password : new String[] { "back`tick", "p\u00e4ssword", "tab\tstop" }) {
			assertEquals("Your new password has a character in it that the login screen doesn't take.",
					say(client, "changepassword password " + password));
		}
		assertEquals("Your password has been changed.", say(client, "changepassword password " + "!\"$%^&*()-_=+[{]};:"));
		waitForAnotherTry();
		assertEquals("Your password has been changed.", say(client, "changepassword " + "!\"$%^&*()-_=+[{]};:" + " '@#~,<.>/?\\|"));
		waitForPassword("careless", "'@#~,<.>/?\\|");
	}

	/**
	 * Hashing keeps a thread busy that others need to log in, so a player may
	 * not ask for it over and over.
	 */
	@Test
	public void testChangePasswordOverAndOver() throws Exception {
		EmbeddedClient client = greeted(new EmbeddedClient(context, "hammerer"));
		client.send(new CommandEvent("changepassword wrong password1"));
		assertEquals("Wait a few seconds before you try that again.", say(client, "changepassword wrong password2"), "already busy with one");

		assertEquals("That isn't your current password.", hear(client), "the first is still answered");
		assertEquals("Wait a few seconds before you try that again.", say(client, "changepassword password password3"), "too soon");
		waitForAnotherTry();
		assertEquals("Your password has been changed.", say(client, "changepassword password password3"));
	}

	/**
	 * A player who leaves before the new password is ready keeps the old one:
	 * they were never told it had changed.
	 */
	@Test
	public void testLeaveWhilstChangingPassword() throws Exception {
		EmbeddedClient client = greeted(new EmbeddedClient(context, "leaver"));
		client.send(new CommandEvent("changepassword password password1"));
		game.pulse();
		assertEquals(List.of(), client.messages());
		client.disconnect();
		game.pulse();
		waitUntilWritten(1);
		assertNotNull(load("leaver", "password"));
		assertNull(load("leaver", "password1"));
	}

	/**
	 * A client that goes away whilst it is being logged in does not leave its
	 * player behind.
	 */
	@Test
	public void testDisconnectWhilstLoggingIn() throws InterruptedException {
		EmbeddedClient client = new EmbeddedClient(context, "hasty");
		while (online("hasty") == null) {
			TimeUnit.MILLISECONDS.sleep(1);
		}
		// registered, but the channel has not been switched to the game yet;
		// closing runs what was queued for its event loop
		client.disconnect();
		game.pulse();
		assertNull(online("hasty"));
		logIn("hasty");
	}

}
