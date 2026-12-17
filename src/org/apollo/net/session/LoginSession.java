package org.apollo.net.session;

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
import io.netty.channel.ChannelFuture;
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
	 * Creates a login session for the specified channel.
	 * @param channel The channel.
	 * @param serverContext The server context.
	 */
	public LoginSession(Channel channel, ServerContext serverContext) {
		super(channel);
		this.serverContext = serverContext;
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
		LoginService loginService = serverContext.getService(LoginService.class);
		loginService.submitLoadRequest(this, request);
	}

	/**
	 * Handles a response from the login service. This is called by a login
	 * worker thread: the login is completed on the channel's event loop so that
	 * the response is written, and the pipeline switched to the game codecs,
	 * before any game event can be written to the channel.
	 * @param request The request this response corresponds to.
	 * @param response The response.
	 */
	public void handlePlayerLoaderResponse(LoginRequest request, PlayerLoaderResponse response) {
		Channel channel = getChannel();
		channel.eventLoop().execute(() -> completeLogin(channel, request, response));
	}

	/**
	 * Completes a login on the channel's event loop.
	 * @param channel The channel.
	 * @param request The request.
	 * @param response The login service's response.
	 */
	private void completeLogin(Channel channel, LoginRequest request, PlayerLoaderResponse response) {
		if (!channel.isActive()) {
			// the client went away whilst the player was being loaded: do not
			// register a player that nothing will ever unregister
			return;
		}

		GameService gameService = serverContext.getService(GameService.class);

		int status = response.getStatus();
		Player player = response.getPlayer();
		int rights = player == null ? 0 : player.getPrivilegeLevel().toInteger();
		boolean log = false;

		if (player != null) {
			GameSession session = new GameSession(channel, serverContext, player);
			player.setSession(session, false /* TODO */);

			RegistrationStatus registrationStatus = gameService.registerPlayer(player);

			if (registrationStatus != RegistrationStatus.OK) {
				player = null;
				if (registrationStatus == RegistrationStatus.ALREADY_ONLINE) {
					status = LoginConstants.STATUS_ACCOUNT_ONLINE;
				} else {
					status = LoginConstants.STATUS_SERVER_FULL;
				}
				rights = 0;
			}
		}

		// on the event loop the response is encoded immediately, so the login
		// codecs can be removed straight after
		ChannelFuture future = channel.writeAndFlush(new LoginResponse(status, rights, log));

		destroy();

		if (player != null) {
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
		} else {
			future.addListener(ChannelFutureListener.CLOSE);
		}
	}

	@Override
	public void destroy() {

	}

}
