package org.apollo.net;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpRequestDecoder;
import io.netty.handler.codec.http.HttpResponseEncoder;
import io.netty.handler.timeout.IdleStateHandler;

/**
 * A {@link ChannelInitializer} for the HTTP update listener.
 * @author Graham
 */
public final class HttpChannelInitializer extends ChannelInitializer<SocketChannel> {

	/**
	 * The maximum length of a request, in bytes.
	 */
	private static final int MAX_REQUEST_LENGTH = 8192;

	/**
	 * The server event handler.
	 */
	private final ApolloHandler handler;

	/**
	 * How long a client has to ask for its file and get it, in seconds.
	 */
	private final int fileTime;

	/**
	 * Creates the HTTP channel initializer.
	 * @param handler The file server event handler.
	 * @param fileTime How long a client has to ask for its file and get it, in
	 * seconds.
	 */
	public HttpChannelInitializer(ApolloHandler handler, int fileTime) {
		this.handler = handler;
		this.fileTime = fileTime;
	}

	@Override
	protected void initChannel(SocketChannel channel) {
		ChannelPipeline pipeline = channel.pipeline();

		// decoders
		pipeline.addLast("decoder", new HttpRequestDecoder());
		pipeline.addLast("aggregator", new HttpObjectAggregator(MAX_REQUEST_LENGTH));

		// encoders
		pipeline.addLast("encoder", new HttpResponseEncoder());

		// handler
		pipeline.addLast("timeout", new IdleStateHandler(NetworkConstants.IDLE_TIME, 0, 0));
		pipeline.addLast("deadline", new DeadlineHandler(fileTime, served -> false)); // it is one file, and that is all
		pipeline.addLast("handler", handler);
	}

}
