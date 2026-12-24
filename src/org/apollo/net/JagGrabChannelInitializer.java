package org.apollo.net;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.apollo.net.codec.jaggrab.JagGrabRequestDecoder;
import org.apollo.net.codec.jaggrab.JagGrabResponseEncoder;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.timeout.IdleStateHandler;

/**
 * A {@link ChannelInitializer} for the JAGGRAB update listener.
 * @author Graham
 */
public final class JagGrabChannelInitializer extends ChannelInitializer<SocketChannel> {

	/**
	 * The maximum length of a request, in bytes.
	 */
	private static final int MAX_REQUEST_LENGTH = 8192;

	/**
	 * The character set used in the request.
	 */
	private static final Charset JAGGRAB_CHARSET = StandardCharsets.US_ASCII;

	/**
	 * Two line feed (LF) characters, which terminate a request.
	 */
	private static final byte[] DOUBLE_LINE_FEED_DELIMITER = { 10, 10 };

	/**
	 * The file server event handler.
	 */
	private final ApolloHandler handler;

	/**
	 * How long a client has to ask for its file and get it, in seconds.
	 */
	private final int fileTime;

	/**
	 * Creates a {@code JAGGRAB} channel initializer.
	 * @param handler The file server event handler.
	 * @param fileTime How long a client has to ask for its file and get it, in
	 * seconds.
	 */
	public JagGrabChannelInitializer(ApolloHandler handler, int fileTime) {
		this.handler = handler;
		this.fileTime = fileTime;
	}

	@Override
	protected void initChannel(SocketChannel channel) {
		ChannelPipeline pipeline = channel.pipeline();

		// decoders
		pipeline.addLast("framer", new DelimiterBasedFrameDecoder(MAX_REQUEST_LENGTH, Unpooled.wrappedBuffer(DOUBLE_LINE_FEED_DELIMITER)));
		pipeline.addLast("string-decoder", new StringDecoder(JAGGRAB_CHARSET));
		pipeline.addLast("jaggrab-decoder", new JagGrabRequestDecoder());

		// encoders
		pipeline.addLast("jaggrab-encoder", new JagGrabResponseEncoder());

		// handler
		pipeline.addLast("timeout", new IdleStateHandler(NetworkConstants.IDLE_TIME, 0, 0));
		pipeline.addLast("deadline", new DeadlineHandler(fileTime, served -> false)); // it is one file, and that is all
		pipeline.addLast("handler", handler);
	}

}
