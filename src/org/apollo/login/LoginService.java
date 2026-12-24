package org.apollo.login;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.Service;
import org.apollo.game.command.CommandListener;
import org.apollo.game.model.Player;
import org.apollo.game.model.World;
import org.apollo.io.player.PlayerLoader;
import org.apollo.io.player.PlayerLoaderResponse;
import org.apollo.io.player.PlayerSave;
import org.apollo.io.player.PlayerSaver;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.net.codec.login.LoginRequest;
import org.apollo.net.release.Release;
import org.apollo.net.session.LoginSession;
import org.apollo.security.PasswordHash;
import org.apollo.util.NameUtil;
import org.apollo.util.NamedThreadFactory;
import org.apollo.util.xml.XmlNode;
import org.apollo.util.xml.XmlParser;

/**
 * The {@link LoginService} manages {@link LoginRequest}s, and saves players'
 * games.
 * <p>
 * A player's name is <em>claimed</em> from before they enter the world until
 * after the save of their logout is written. Whilst it is, nobody can log in
 * with it, so nobody enters with a save whilst a newer one is on its way, and
 * a player is never in the world twice.
 * @author Graham
 */
public final class LoginService extends Service {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(LoginService.class.getName());

	/**
	 * The number of threads that load players. A fixed number, so that a rush
	 * of logins waits its turn instead of starting a thread each.
	 */
	private static final int LOADER_THREADS = 8;

	/**
	 * How many logins may wait for one of them, about as many as they deal
	 * with in ten seconds: a client waits for thirty.
	 */
	private static final int MAXIMUM_WAITING = 1000;

	/**
	 * The number of threads that save players.
	 */
	private static final int SAVER_THREADS = 4;

	/**
	 * The name of the command that changes a player's password.
	 */
	private static final String CHANGE_PASSWORD = "changepassword";

	/**
	 * How long to wait for the last saves when the server stops, in seconds.
	 */
	private static final int STOP_TIMEOUT = 60;

	/**
	 * The {@link ExecutorService} to which {@link PlayerLoaderWorker}s are
	 * submitted.
	 */
	private final ExecutorService loaders = new ThreadPoolExecutor(LOADER_THREADS, LOADER_THREADS, 0, TimeUnit.SECONDS,
			new LinkedBlockingQueue<>(MAXIMUM_WAITING), new NamedThreadFactory("PlayerLoader"));

	/**
	 * The {@link ExecutorService}s to which {@link PlayerSaverWorker}s are
	 * submitted. Each has one thread, and a player's saves all go to the same
	 * one, so they are written in the order they were made.
	 */
	private final ExecutorService[] savers = new ExecutorService[SAVER_THREADS];

	/**
	 * The names of the players who are playing.
	 */
	private final NameClaims claims = new NameClaims();

	/**
	 * What hears {@code ::changepassword} whilst the service runs.
	 */
	private final CommandListener changePassword = new ChangePasswordCommandListener(this);

	/**
	 * The current {@link PlayerLoader}.
	 */
	private PlayerLoader loader;

	/**
	 * The current {@link PlayerSaver}.
	 */
	private PlayerSaver saver;

	/**
	 * Creates the login service.
	 * @throws Exception if an error occurs.
	 */
	public LoginService() throws Exception {
		init();
		startSavers();
	}

	/**
	 * Creates the login service with a loader and saver, rather than those
	 * {@code data/login.xml} names.
	 * @param loader The player loader.
	 * @param saver The player saver.
	 */
	public LoginService(PlayerLoader loader, PlayerSaver saver) {
		this.loader = loader;
		this.saver = saver;
		startSavers();
	}

	/**
	 * Creates the threads that save players.
	 */
	private void startSavers() {
		NamedThreadFactory factory = new NamedThreadFactory("PlayerSaver");
		for (int i = 0; i < savers.length; i++) {
			savers[i] = Executors.newSingleThreadExecutor(factory);
		}
	}

	/**
	 * Initialises the login service.
	 * @throws Exception if an error occurs.
	 */
	private void init() throws Exception {
		XmlParser parser = new XmlParser();
		XmlNode rootNode;

		try (InputStream is = new FileInputStream("data/login.xml")) {
			rootNode = parser.parse(is);
		}

		if (!rootNode.getName().equals("login")) {
			throw new Exception("unexpected root node name");
		}

		XmlNode loaderNode = rootNode.getChild("loader");
		if (loaderNode == null || !loaderNode.hasValue()) {
			throw new Exception("no loader child node or value");
		}

		XmlNode saverNode = rootNode.getChild("saver");
		if (saverNode == null || !saverNode.hasValue()) {
			throw new Exception("no saver child node or value");
		}

		Class<?> loaderClazz = Class.forName(loaderNode.getValue());
		Class<?> saverClazz = Class.forName(saverNode.getValue());

		loader = (PlayerLoader) loaderClazz.getDeclaredConstructor().newInstance();
		saver = (PlayerSaver) saverClazz.getDeclaredConstructor().newInstance();
	}

	/**
	 * Submits a login request.
	 * @param session The session submitting this request.
	 * @param request The login request.
	 */
	public void submitLoadRequest(LoginSession session, LoginRequest request) {
		Release release = session.getRelease();
		if (release.getReleaseNumber() != request.getReleaseNumber()) {
			// TODO check archive 0 CRCs
			session.handlePlayerLoaderResponse(request, new PlayerLoaderResponse(LoginConstants.STATUS_GAME_UPDATED));
			return;
		}
		if (!NameUtil.isValidName(request.getCredentials().getUsername())) {
			session.handlePlayerLoaderResponse(request, new PlayerLoaderResponse(LoginConstants.STATUS_INVALID_CREDENTIALS));
			return;
		}

		long name = request.getCredentials().getEncodedUsername();
		if (claims.isClaimed(name)) {
			session.handlePlayerLoaderResponse(request, PlayerLoaderWorker.refuseClaimed(request));
			return;
		}

		try {
			loaders.execute(new PlayerLoaderWorker(loader, session, request, claims));
		} catch (RejectedExecutionException e) {
			// more than can be dealt with in the time a client waits: this has
			// it try again by itself in a moment
			session.handlePlayerLoaderResponse(request, new PlayerLoaderResponse(LoginConstants.STATUS_DELAY));
		}
	}

	/**
	 * Submits a save request. Called on the game thread, or under the game
	 * lock: the player is copied before this returns, and the copy is written
	 * on another thread.
	 * @param player The player to save.
	 * @param leaving Whether the player is leaving the world: their name is
	 * free once this save is written.
	 */
	public void submitSaveRequest(Player player, boolean leaving) {
		long name = player.getEncodedName();
		Runnable finished = leaving ? () -> claims.release(name) : () -> { };

		try {
			PlayerSave save = saver.capture(player);
			savers[(int) Long.remainderUnsigned(name, savers.length)].execute(new PlayerSaverWorker(player.getName(), save, finished));
		} catch (Throwable t) {
			// even an Error: the players after this one must be saved too, and
			// this one must be able to come back
			logger.log(Level.SEVERE, "Unable to save " + player.getName() + "'s game.", t);
			finished.run();
		}
	}

	/**
	 * Hashes a new password for a player, if they know the one they have. It
	 * is slow, so a login thread does it, in turn with the players logging in.
	 * @param hash The hash of the password they have.
	 * @param current What they say it is.
	 * @param replacement The new password.
	 * @return The hash of the new password, once it is ready, or nothing if
	 * what they said was wrong. Giving it to the player is left to the caller,
	 * on the game thread.
	 */
	Future<Optional<PasswordHash>> changePassword(PasswordHash hash, String current, String replacement) {
		try {
			return loaders.submit(() -> hash.matches(current) ? Optional.of(PasswordHash.of(replacement)) : Optional.empty());
		} catch (RejectedExecutionException e) { // too many are logging in
			return CompletableFuture.failedFuture(e);
		}
	}

	/**
	 * Starts the login service: adds the {@code ::changepassword} command.
	 */
	@Override
	public void start() {
		World.getWorld().getCommandDispatcher().register(CHANGE_PASSWORD, changePassword);
	}

	/**
	 * Stops the login service, waiting until every save has been written.
	 * Nobody can log in or be saved afterwards.
	 */
	@Override
	public void stop() {
		World.getWorld().getCommandDispatcher().unregister(CHANGE_PASSWORD, changePassword);
		loaders.shutdownNow();
		for (ExecutorService executor : savers) {
			executor.shutdown();
		}

		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(STOP_TIMEOUT);
		try {
			for (ExecutorService executor : savers) {
				if (!executor.awaitTermination(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
					logger.severe("Gave up waiting for players' games to be saved.");
					return;
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

}
