package org.apollo.net;

import org.apollo.net.codec.handshake.HandshakeDecoder;
import org.apollo.net.session.LoginSession;
import org.apollo.net.session.Session;
import org.apollo.security.RsaKey;

import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.timeout.IdleStateHandler;

/**
 * A {@link ChannelInitializer} for the service listener, which accepts both
 * game and 'on-demand' update connections. The handshake decoder replaces
 * itself with the codecs of the requested service.
 * @author Graham
 */
public final class ServiceChannelInitializer extends ChannelInitializer<SocketChannel> {

	/**
	 * The network event handler.
	 */
	private final ApolloHandler handler;

	/**
	 * The key used to decrypt login requests, or {@code null}.
	 */
	private final RsaKey rsaKey;

	/**
	 * How long a client has to get into the game, or to start loading files,
	 * in seconds.
	 */
	private final int loginTime;

	/**
	 * Creates the service channel initializer.
	 * @param handler The networking event handler.
	 * @param rsaKey The key used to decrypt login requests, or {@code null} if
	 * clients send them unencrypted.
	 * @param loginTime How long a client has to get into the game, or to start
	 * loading files, in seconds.
	 */
	public ServiceChannelInitializer(ApolloHandler handler, RsaKey rsaKey, int loginTime) {
		this.handler = handler;
		this.rsaKey = rsaKey;
		this.loginTime = loginTime;
	}

	@Override
	protected void initChannel(SocketChannel channel) {
		ChannelPipeline pipeline = channel.pipeline();
		pipeline.addLast("handshakeDecoder", new HandshakeDecoder(rsaKey));
		pipeline.addLast("timeout", new IdleStateHandler(NetworkConstants.IDLE_TIME, 0, 0));
		pipeline.addLast("deadline", new DeadlineHandler(loginTime, ServiceChannelInitializer::isServed));
		pipeline.addLast("slow-clients", new SlowClientHandler(NetworkConstants.MAXIMUM_UNSENT));
		pipeline.addLast("handler", handler);
	}

	/**
	 * Checks if a client has got what it connected for: it is in the game, or
	 * loading files.
	 * @param channel The client's channel.
	 * @return {@code false} if it has not said what it wants yet, or has not
	 * finished logging in.
	 */
	private static boolean isServed(Channel channel) {
		Session session = channel.attr(ApolloHandler.SESSION_KEY).get();
		return session != null && !(session instanceof LoginSession);
	}

}
