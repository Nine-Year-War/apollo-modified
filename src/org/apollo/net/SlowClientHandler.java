package org.apollo.net;

import java.util.logging.Logger;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.WriteBufferWaterMark;

/**
 * Cuts off a client that does not read what it is sent. What it leaves unread
 * is kept in memory that all connections share, so one client that asks for
 * files and never reads them could otherwise use up everyone's.
 */
public final class SlowClientHandler extends ChannelInboundHandlerAdapter {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(SlowClientHandler.class.getName());

	/**
	 * How much may wait to be sent, in bytes.
	 */
	private final int limit;

	/**
	 * Creates the handler.
	 * @param limit How much may wait to be sent, in bytes.
	 */
	public SlowClientHandler(int limit) {
		this.limit = limit;
	}

	@Override
	public void handlerAdded(ChannelHandlerContext ctx) {
		// Netty keeps count, and calls the channel unwritable past the limit
		ctx.channel().config().setWriteBufferWaterMark(new WriteBufferWaterMark(limit / 2, limit));
	}

	@Override
	public void channelWritabilityChanged(ChannelHandlerContext ctx) {
		Channel channel = ctx.channel();
		if (!channel.isWritable() && channel.isOpen()) {
			logger.info("Client is not reading what it is sent: " + channel + ", closing...");
			ctx.close(); // which also lets go of what was waiting
		}
		ctx.fireChannelWritabilityChanged();
	}

}
