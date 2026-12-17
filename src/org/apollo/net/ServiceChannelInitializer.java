package org.apollo.net;

import org.apollo.net.codec.handshake.HandshakeDecoder;
import org.apollo.security.RsaKey;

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
	 * Creates the service channel initializer.
	 * @param handler The networking event handler.
	 * @param rsaKey The key used to decrypt login requests, or {@code null} if
	 * clients send them unencrypted.
	 */
	public ServiceChannelInitializer(ApolloHandler handler, RsaKey rsaKey) {
		this.handler = handler;
		this.rsaKey = rsaKey;
	}

	@Override
	protected void initChannel(SocketChannel channel) {
		ChannelPipeline pipeline = channel.pipeline();
		pipeline.addLast("handshakeDecoder", new HandshakeDecoder(rsaKey));
		pipeline.addLast("timeout", new IdleStateHandler(NetworkConstants.IDLE_TIME, 0, 0));
		pipeline.addLast("handler", handler);
	}

}
