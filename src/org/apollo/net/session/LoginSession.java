package org.apollo.net.session;

import java.net.InetAddress;
import java.net.InetSocketAddress;

import org.apollo.ServerContext;
import org.apollo.game.GameService;
import org.apollo.game.model.Player;
import org.apollo.game.model.World.RegistrationStatus;
import org.apollo.io.player.PlayerLoaderResponse;
import org.apollo.login.LoginService;
import org.apollo.net.ApolloHandler;
import org.apollo.net.codec.game.GameEventDecoder;
import org.apollo.net.codec.game.GameEventEncoder;
import org.apollo.net.codec.game.GamePacketDecoder;
import org.apollo.net.codec.game.GamePacketEncoder;
import org.apollo.net.codec.login.LoginConstants;
import org.apollo.net.codec.login.LoginRequest;
import org.apollo.net.codec.login.LoginResponse;
import org.apollo.net.release.Release;
import org.apollo.security.IsaacRandomPair;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelPipeline;

/**
 * A login session.
 * @author Graham
 */
public final class LoginSession extends Session {

	/**
	 * The server context.
	 */
	private final ServerContext serverContext;

	/**
	 * The client's address, or {@code null} if it had gone already.
	 */
	private final InetAddress address;

	/**
	 * Creates a login session for the specified channel.
	 * @param channel The channel.
	 * @param serverContext The server context.
	 */
	public LoginSession(Channel channel, ServerContext serverContext) {
		super(channel);
		this.serverContext = serverContext;
		this.address = channel.remoteAddress() instanceof InetSocketAddress remote ? remote.getAddress() : null;
	}

	@Override
	public void messageReceived(Object message) throws Exception {
		if (message.getClass() == LoginRequest.class) {
			handleLoginRequest((LoginRequest) message);
		}
	}

	/**
	 * Gets the release.
	 * @return The release.
	 */
	public Release getRelease() {
		return serverContext.getRelease();
	}

	/**
	 * Handles a login request.
	 * @param request The login request.
	 */
	private void handleLoginRequest(LoginRequest request) {
		if (address != null && !serverContext.getAddressLimits().mayLogIn(address)) {
			handlePlayerLoaderResponse(request, new PlayerLoaderResponse(LoginConstants.STATUS_TOO_MANY_LOGINS));
			return;
		}
		LoginService loginService = serverContext.getService(LoginService.class);
		loginService.submitLoadRequest(this, request);
	}

	/**
	 * Handles a response from the login service. Called on a login worker
	 * thread, which (as in the original Apollo) is where the player is
	 * registered: registration waits for the game lock, which a network thread
	 * must never do. Entering the game is then handed to the channel's event
	 * loop, queued whilst the game lock is still held, so it runs before any
	 * packet the next pulse writes for the player.
	 * @param request The request this response corresponds to.
	 * @param response The response.
	 * @return {@code true} if the player is now in the world, {@code false} if
	 * the login failed.
	 */
	public boolean handlePlayerLoaderResponse(LoginRequest request, PlayerLoaderResponse response) {
		Channel channel = getChannel();
		GameService gameService = serverContext.getService(GameService.class);

		int status = response.getStatus();
		Player player = response.getPlayer();
		boolean log = false;

		if (status == LoginConstants.STATUS_INVALID_CREDENTIALS && address != null) {
			serverContext.getAddressLimits().loginFailed(address);
		}

		if (player != null) {
			if (!channel.isActive()) {
				// the client went away whilst the player was being loaded
				destroy();
				return false;
			}

			GameSession session = new GameSession(channel, serverContext, player);
			player.setSession(session, false /* TODO */);

			Player registered = player;
			int rights = player.getPrivilegeLevel().toInteger();
			RegistrationStatus registrationStatus = gameService.registerPlayer(player,
					() -> channel.eventLoop().execute(() -> enterGame(channel, request, registered, rights)));

			if (registrationStatus == RegistrationStatus.OK) {
				destroy();
				return true;
			}

			status = registrationStatus == RegistrationStatus.ALREADY_ONLINE ? LoginConstants.STATUS_ACCOUNT_ONLINE
					: LoginConstants.STATUS_SERVER_FULL;
		}

		// the login failed: answer and close
		channel.writeAndFlush(new LoginResponse(status, 0, log)).addListener(ChannelFutureListener.CLOSE);
		destroy();
		return false;
	}

	/**
	 * Completes a successful login on the channel's event loop: sends the
	 * response and switches the pipeline from the login to the game codecs.
	 * @param channel The channel.
	 * @param request The login request.
	 * @param player The registered player.
	 * @param rights The player's privilege level, as sent to the client.
	 */
	private void enterGame(Channel channel, LoginRequest request, Player player, int rights) {
		if (!channel.isActive()) {
			// the client left after the player was registered, before this
			// session became the channel's game session: unregister the player
			// as a disconnect would
			serverContext.getService(GameService.class).unregisterPlayer(player);
			return;
		}

		// on the event loop the response is encoded immediately, so the login
		// codecs can be removed straight after
		channel.writeAndFlush(new LoginResponse(LoginConstants.STATUS_OK, rights, false));

		IsaacRandomPair randomPair = request.getRandomPair();
		Release release = serverContext.getRelease();

		ChannelPipeline pipeline = channel.pipeline();
		pipeline.addFirst("eventEncoder", new GameEventEncoder(release));
		pipeline.addBefore("eventEncoder", "gameEncoder", new GamePacketEncoder(randomPair.getEncodingRandom()));
		pipeline.addBefore("handler", "gameDecoder", new GamePacketDecoder(randomPair.getDecodingRandom(), release));
		pipeline.addAfter("gameDecoder", "eventDecoder", new GameEventDecoder(release));

		pipeline.remove("loginEncoder");
		// removing the login decoder hands any bytes the client has already
		// sent on to the game decoder
		pipeline.remove("loginDecoder");

		channel.attr(ApolloHandler.SESSION_KEY).set(player.getSession());
	}

	@Override
	public void destroy() {

	}

}
