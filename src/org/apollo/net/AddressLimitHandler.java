package org.apollo.net;

import java.net.InetAddress;
import java.net.InetSocketAddress;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

/**
 * Holds the connections a listener accepts to {@link AddressLimits}. This goes
 * in the listener's own pipeline, not in those of its connections: one that is
 * refused is closed before anything is set up for it.
 */
public final class AddressLimitHandler extends ChannelInboundHandlerAdapter {

	/**
	 * The limits.
	 */
	private final AddressLimits limits;

	/**
	 * Creates the handler.
	 * @param limits The limits.
	 */
	public AddressLimitHandler(AddressLimits limits) {
		this.limits = limits;
	}

	@Override
	public void channelRead(ChannelHandlerContext ctx, Object message) {
		// what a listener reads is connections
		Channel connection = (Channel) message;
		if (connection.remoteAddress() instanceof InetSocketAddress remote) { // null if it has gone already
			InetAddress address = remote.getAddress();
			if (!limits.connect(address)) {
				connection.unsafe().closeForcibly();
				return;
			}
			connection.closeFuture().addListener(closed -> limits.disconnect(address));
		}
		ctx.fireChannelRead(message);
	}

}
