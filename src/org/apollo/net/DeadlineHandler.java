package org.apollo.net;

import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

/**
 * Cuts off a connection that has not got where it was going in time. One that
 * sends nothing is cut off soon enough for that, but a byte every few seconds
 * would keep it open for ever, along with whatever the server holds for it.
 */
public final class DeadlineHandler extends ChannelInboundHandlerAdapter {

	/**
	 * How long it has, in seconds.
	 */
	private final int seconds;

	/**
	 * Checks if a connection has got there, and may stay.
	 */
	private final Predicate<Channel> arrived;

	/**
	 * Closes the connection, once it is time.
	 */
	private Future<?> deadline;

	/**
	 * Creates the handler.
	 * @param seconds How long the connection has, in seconds.
	 * @param arrived Checks if it has got where it was going, and may stay.
	 */
	public DeadlineHandler(int seconds, Predicate<Channel> arrived) {
		this.seconds = seconds;
		this.arrived = arrived;
	}

	@Override
	public void channelActive(ChannelHandlerContext ctx) {
		deadline = ctx.executor().schedule(() -> {
			if (!arrived.test(ctx.channel())) {
				ctx.close();
			}
		}, seconds, TimeUnit.SECONDS);
		ctx.fireChannelActive();
	}

	@Override
	public void channelInactive(ChannelHandlerContext ctx) {
		if (deadline != null) {
			deadline.cancel(false); // or it would keep the connection in memory
		}
		ctx.fireChannelInactive();
	}

}
