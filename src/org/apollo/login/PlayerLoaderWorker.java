package org.apollo.login;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.io.player.PlayerLoader;
import org.apollo.io.player.PlayerLoaderResponse;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.net.codec.login.LoginRequest;
import org.apollo.net.session.LoginSession;

/**
 * A class which processes a single login request. The player's name is claimed
 * once their password turns out to be right, not before: otherwise anyone
 * could keep them out by trying wrong ones.
 * @author Graham
 */
final class PlayerLoaderWorker implements Runnable {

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
	 * The names of the players who are playing.
	 */
	private final NameClaims claims;

	/**
	 * Creates a {@link PlayerLoaderWorker} which will do the work for a single
	 * player load request.
	 * @param loader The current player loader.
	 * @param session The {@link LoginSession} which initiated the request.
	 * @param request The {@link LoginRequest} object.
	 * @param claims The names of the players who are playing.
	 */
	PlayerLoaderWorker(PlayerLoader loader, LoginSession session, LoginRequest request, NameClaims claims) {
		this.loader = loader;
		this.session = session;
		this.request = request;
		this.claims = claims;
	}

	@Override
	public void run() {
		long name = request.getCredentials().getEncodedUsername();
		long releases = claims.getReleases();
		PlayerLoaderResponse response = load();
		if (response.getPlayer() == null) {
			answer(response); // whose name it is says nothing about who is asking
			return;
		}
		if (!claims.claim(name)) {
			answer(refuseClaimed(request));
			return;
		}

		boolean entered = false;
		try {
			if (claims.getReleases() != releases) {
				// somebody's game was saved meanwhile, perhaps this very one:
				// read it again, now that it cannot change any more
				response = load();
			}
			entered = answer(response);
		} finally {
			if (!entered) {
				claims.release(name);
			}
		}
	}

	/**
	 * Refuses a login with the name of a player who is playing. A client that
	 * lost its connection logs in again by itself, and keeps trying when told
	 * to wait, until the old one is noticed.
	 * @param request The request.
	 * @return The answer.
	 */
	static PlayerLoaderResponse refuseClaimed(LoginRequest request) {
		return new PlayerLoaderResponse(request.isReconnecting() ? LoginConstants.STATUS_DELAY : LoginConstants.STATUS_ACCOUNT_ONLINE);
	}

	/**
	 * Answers the request.
	 * @param response The answer.
	 * @return {@code true} if the player is now in the world.
	 */
	private boolean answer(PlayerLoaderResponse response) {
		try {
			return session.handlePlayerLoaderResponse(request, response);
		} catch (Exception e) {
			logger.log(Level.SEVERE, "Unable to log a player in.", e);
			return false;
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
