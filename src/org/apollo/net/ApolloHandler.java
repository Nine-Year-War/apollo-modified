package org.apollo.net;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.ServerContext;
import org.apollo.net.codec.handshake.HandshakeConstants;
import org.apollo.net.codec.handshake.HandshakeMessage;
import org.apollo.net.codec.jaggrab.JagGrabRequest;
import org.apollo.net.session.LoginSession;
import org.apollo.net.session.Session;
import org.apollo.net.session.UpdateSession;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.HttpRequest;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.AttributeKey;

/**
 * An implementation of {@link SimpleChannelInboundHandler} which handles
 * incoming upstream events from Netty. One instance is shared by every
 * channel; per-channel state lives in the channel's {@link #SESSION_KEY}
 * attribute.
 * @author Graham
 */
@Sharable
public final class ApolloHandler extends SimpleChannelInboundHandler<Object> {

	/**
	 * The channel attribute holding the channel's {@link Session}.
	 */
	public static final AttributeKey<Session> SESSION_KEY = AttributeKey.valueOf("apollo.session");

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(ApolloHandler.class.getName());

	/**
	 * The server context.
	 */
	private final ServerContext serverContext;

	/**
	 * Creates the Apollo event handler.
	 * @param context The server context.
	 */
	public ApolloHandler(ServerContext context) {
		this.serverContext = context;
	}

	@Override
	public void channelActive(ChannelHandlerContext ctx) throws Exception {
		Channel channel = ctx.channel();
		logger.info("Channel connected: " + channel);
		serverContext.getChannelGroup().add(channel);
		super.channelActive(ctx);
	}

	@Override
	public void channelInactive(ChannelHandlerContext ctx) throws Exception {
		Channel channel = ctx.channel();
		logger.info("Channel disconnected: " + channel);
		serverContext.getChannelGroup().remove(channel);

		Session session = channel.attr(SESSION_KEY).getAndSet(null);
		if (session != null) {
			session.destroy();
		}
		super.channelInactive(ctx);
	}

	@Override
	public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
		if (evt instanceof IdleStateEvent) {
			ctx.close();
		} else {
			super.userEventTriggered(ctx, evt);
		}
	}

	@Override
	protected void channelRead0(ChannelHandlerContext ctx, Object msg) throws Exception {
		Channel channel = ctx.channel();
		Session session = channel.attr(SESSION_KEY).get();
		if (session != null) {
			session.messageReceived(msg);
			return;
		}

		if (msg instanceof HttpRequest || msg instanceof JagGrabRequest) {
			// not stored as the session: the connection is closed once the
			// request has been served
			new UpdateSession(channel, serverContext).messageReceived(msg);
		} else if (msg instanceof HandshakeMessage handshake) {
			switch (handshake.getServiceId()) {
			case HandshakeConstants.SERVICE_GAME:
				channel.attr(SESSION_KEY).set(new LoginSession(channel, serverContext));
				break;
			case HandshakeConstants.SERVICE_UPDATE:
				channel.attr(SESSION_KEY).set(new UpdateSession(channel, serverContext));
				break;
			default:
				throw new IllegalStateException("Invalid service id: " + handshake.getServiceId());
			}
		} else {
			throw new IllegalStateException("Unexpected message before handshake: " + msg.getClass().getName());
		}
	}

	@Override
	public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
		if (cause instanceof IOException) {
			// the client dropped the connection (e.g. closed the game): routine
			logger.fine("I/O error for channel " + ctx.channel() + ": " + cause.getMessage());
		} else {
			logger.log(Level.WARNING, "Exception occurred for channel: " + ctx.channel() + ", closing...", cause);
		}
		ctx.close();
	}

}
