package org.apollo.login;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.io.player.PlayerLoader;
import org.apollo.io.player.PlayerLoaderResponse;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.net.codec.login.LoginRequest;
import org.apollo.net.session.LoginSession;

/**
 * A class which processes a single login request.
 * @author Graham
 */
public final class PlayerLoaderWorker implements Runnable {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(PlayerLoaderWorker.class.getName());

	/**
	 * The player loader.
	 */
	private final PlayerLoader loader;

	/**
	 * The session that submitted the request.
	 */
	private final LoginSession session;

	/**
	 * The request.
	 */
	private final LoginRequest request;

	/**
	 * What to do if the login fails.
	 */
	private final Runnable failed;

	/**
	 * Creates a {@link PlayerLoaderWorker} which will do the work for a single
	 * player load request.
	 * @param loader The current player loader.
	 * @param session The {@link LoginSession} which initiated the request.
	 * @param request The {@link LoginRequest} object.
	 * @param failed What to do if the player does not enter the world.
	 */
	public PlayerLoaderWorker(PlayerLoader loader, LoginSession session, LoginRequest request, Runnable failed) {
		this.loader = loader;
		this.session = session;
		this.request = request;
		this.failed = failed;
	}

	@Override
	public void run() {
		boolean entered = false;
		try {
			entered = session.handlePlayerLoaderResponse(request, load());
		} catch (Exception e) {
			logger.log(Level.SEVERE, "Unable to log a player in.", e);
		} finally {
			if (!entered) {
				failed.run();
			}
		}
	}

	/**
	 * Loads the player.
	 * @return The response.
	 */
	private PlayerLoaderResponse load() {
		try {
			return loader.loadPlayer(request.getCredentials());
		} catch (Exception e) {
			logger.log(Level.SEVERE, "Unable to load player's game.", e);
			return new PlayerLoaderResponse(LoginConstants.STATUS_COULD_NOT_COMPLETE);
		}
	}

}
