package org.apollo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.net.InetAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;

import org.apollo.game.GameService;
import org.apollo.game.event.impl.CommandEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.Skill;
import org.apollo.game.model.World;
import org.apollo.io.player.PlayerLoader;
import org.apollo.io.player.PlayerLoaderResponse;
import org.apollo.io.player.impl.BinaryPlayerLoader;
import org.apollo.io.player.impl.BinaryPlayerSaver;
import org.apollo.login.LoginService;
import org.apollo.net.AddressLimits;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.net.release.r317.Release317;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests what those who log in, or try to, can do to others who do: nothing.
 */
@Timeout(60)
public final class TestLogins {

	/**
	 * A password that is nobody's.
	 */
	private static final String WRONG = "guess";

	/**
	 * Where the saves are kept.
	 */
	@TempDir
	Path saves;

	/**
	 * Loads games, and waits for the test before saying what it loaded.
	 */
	private final class WaitingLoader implements PlayerLoader {

		/**
		 * The password it waits with, or {@code null}.
		 */
		private volatile String waiting;

		/**
		 * Whether it turns away whoever it has not started on, which takes no
		 * time: a new player's password takes a lot of hashing.
		 */
		private volatile boolean turningAway;

		/**
		 * How many games it has loaded and is waiting with.
		 */
		private final Semaphore loaded = new Semaphore(0);

		/**
		 * Opened when it need not wait any more.
		 */
		private final CountDownLatch gate = new CountDownLatch(1);

		@Override
		public PlayerLoaderResponse loadPlayer(PlayerCredentials credentials) throws Exception {
			if (turningAway) {
				return new PlayerLoaderResponse(LoginConstants.STATUS_COULD_NOT_COMPLETE);
			}
			PlayerLoaderResponse response = new BinaryPlayerLoader(saves).loadPlayer(credentials);
			if (credentials.getPassword().equals(waiting)) {
				loaded.release();
				gate.await();
			}
			return response;
		}

	}

	/**
	 * The loader.
	 */
	private final WaitingLoader loader = new WaitingLoader();

	/**
	 * The game.
	 */
	private GameService game;

	/**
	 * The server's context.
	 */
	private ServerContext context;

	/**
	 * Starts the services.
	 * @throws Exception if they cannot be.
	 */
	@BeforeEach
	public void start() throws Exception {
		game = new GameService();
		LoginService login = new LoginService(loader, new BinaryPlayerSaver(saves));
		context = new ServerContext(new Release317(), new ServerConfig(317, 377, 1, 2, 3, 30, null), new ServiceManager(game, login));
		login.start(); // which adds a command
	}

	/**
	 * Stops them.
	 */
	@AfterEach
	public void stop() {
		loader.gate.countDown();
		context.getServiceManager().stopAll();
	}

	/**
	 * Logs a player in, as often as it takes for their last save to be
	 * written.
	 * @param name Their name.
	 * @return The client.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	private EmbeddedClient logIn(String name) throws InterruptedException {
		while (true) {
			EmbeddedClient client = new EmbeddedClient(context, name);
			while (client.player() == null && !client.isAnswered()) {
				Thread.sleep(1);
			}
			if (client.player() != null) {
				client.enter();
				return client;
			}
			assertEquals(LoginConstants.STATUS_ACCOUNT_ONLINE, client.answer());
		}
	}

	/**
	 * Logs a player in for the first time, and out again.
	 * @param name Their name.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	private void visit(String name) throws InterruptedException {
		logIn(name).disconnect();
		game.pulse();
		logIn(name).disconnect(); // so they have been saved
		game.pulse();
	}

	/**
	 * Tests somebody guessing at a player's password when they log in: they
	 * are let in, and the guess is still wrong. (They used to be told that
	 * they were logged in already.)
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testAGuessKeepsNobodyOut() throws InterruptedException {
		visit("owner");
		loader.waiting = WRONG;
		EmbeddedClient guesser;
		do { // the name is free a moment after the save is written
			guesser = new EmbeddedClient(context, "owner", WRONG);
			Thread.sleep(20);
		} while (guesser.isAnswered());
		loader.loaded.acquire();

		EmbeddedClient owner = new EmbeddedClient(context, "owner");
		assertNotNull(owner.enter());
		loader.gate.countDown();
		assertEquals(LoginConstants.STATUS_INVALID_CREDENTIALS, guesser.answer());
		assertNotNull(owner.player(), "still there");
		assertEquals(LoginConstants.STATUS_ACCOUNT_ONLINE, new EmbeddedClient(context, "owner").answer(), "and not twice");
	}

	/**
	 * Tests a login that read the player's save, and was then overtaken by
	 * another that played and saved again: it comes back with the game as it
	 * is now, not as it read it. Anything else would double their items.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testAnOldGameIsNotBroughtBack() throws InterruptedException {
		visit("twice");
		loader.waiting = "password";
		EmbeddedClient slow;
		do {
			slow = new EmbeddedClient(context, "twice");
			Thread.sleep(20);
		} while (slow.isAnswered());
		loader.loaded.acquire();
		loader.waiting = null;

		EmbeddedClient quick = new EmbeddedClient(context, "twice");
		quick.enter().getSkillSet().setSkill(Skill.MAGIC, new Skill(13034431, 99, 99));
		quick.disconnect();
		game.pulse();
		assertNull(quick.player());
		logIn("twice").disconnect(); // once it is saved
		game.pulse();
		while (new EmbeddedClient(context, "twice", WRONG).answer() == LoginConstants.STATUS_ACCOUNT_ONLINE) {
			Thread.sleep(1); // and again
		}

		loader.gate.countDown();
		Player player = slow.enter();
		assertEquals(99, player.getSkillSet().getSkill(Skill.MAGIC).getMaximumLevel());
	}

	/**
	 * Tests more logins than can be dealt with for now: the last are told to
	 * try again in a moment, which the client does by itself, instead of all
	 * waiting for longer than a client does.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testTooManyAtOnce() throws InterruptedException {
		EmbeddedClient inside = logIn("inside");
		game.pulse(); // they are welcomed
		loader.waiting = "password";
		List<EmbeddedClient> clients = new ArrayList<>();
		EmbeddedClient last;
		do {
			last = new EmbeddedClient(context, "crowd" + clients.size());
			clients.add(last);
		} while (!last.isAnswered() && clients.size() < 5000);
		assertEquals(LoginConstants.STATUS_DELAY, last.answer(), "the " + clients.size() + "th");

		// a new password needs the same threads: it cannot be had now, but it can later
		assertEquals("Your password couldn't be changed.", changePassword(inside));
		loader.turningAway = true;
		loader.gate.countDown();
		assertNotNull(clients.getFirst().enter());
		for (int tick = 0; tick < 10; tick++) {
			game.pulse();
		}
		assertEquals("Your password has been changed.", changePassword(inside));
	}

	/**
	 * Has a player change their password, and waits for what comes of it.
	 * @param client Their client.
	 * @return What they are told.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	private String changePassword(EmbeddedClient client) throws InterruptedException {
		int before = client.messages().size();
		client.send(new CommandEvent("changepassword password replacement"));
		while (client.messages().size() == before) {
			game.pulse();
			Thread.sleep(10);
		}
		return client.messages().getLast();
	}

	/**
	 * Tests guessing at passwords from one address: after some wrong ones
	 * nothing more is even looked at from there, whoever's password it is,
	 * and it costs nobody anywhere else anything.
	 * @throws Exception if an address is not one.
	 */
	@Test
	public void testGuessing() throws Exception {
		visit("guessed");
		logIn("guessed").disconnect();
		game.pulse();
		InetAddress here = InetAddress.getByName("192.0.2.1"), there = InetAddress.getByName("192.0.2.2");
		int wrong = 0, answer;
		while ((answer = new EmbeddedClient(context, "guessed", WRONG, false, here).answer()) != LoginConstants.STATUS_TOO_MANY_LOGINS) {
			if (answer == LoginConstants.STATUS_INVALID_CREDENTIALS) {
				wrong++;
			}
		}
		assertEquals(AddressLimits.FAILED_LOGINS, wrong);
		assertEquals(LoginConstants.STATUS_TOO_MANY_LOGINS, new EmbeddedClient(context, "guessed", "password", false, here).answer());

		EmbeddedClient owner = new EmbeddedClient(context, "guessed", "password", false, there);
		assertNotNull(owner.enter());
		assertFalse(owner.player().isDead());
	}

}
