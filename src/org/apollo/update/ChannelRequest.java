package org.apollo.update;

import java.util.concurrent.atomic.AtomicLong;

import io.netty.channel.Channel;

/**
 * A specialised request which contains a channel as well as the request object
 * itself.
 * @author Graham
 * @param <T> The type of request.
 */
public final class ChannelRequest<T> implements Comparable<ChannelRequest<T>> {

	/**
	 * The number of requests made so far.
	 */
	private static final AtomicLong count = new AtomicLong();

	/**
	 * This request's place in the order they were made in.
	 */
	private final long number = count.getAndIncrement();

	/**
	 * The channel.
	 */
	private final Channel channel;

	/**
	 * The request.
	 */
	private final T request;

	/**
	 * Creates a new channel request.
	 * @param channel The channel.
	 * @param request The request.
	 */
	public ChannelRequest(Channel channel, T request) {
		this.channel = channel;
		this.request = request;
	}

	/**
	 * Gets the channel.
	 * @return The channel.
	 */
	public Channel getChannel() {
		return channel;
	}

	/**
	 * Gets the request.
	 * @return The request.
	 */
	public T getRequest() {
		return request;
	}

	/**
	 * Compares the requests themselves, if they can be, and serves equally
	 * urgent ones first come, first served.
	 */
	@SuppressWarnings("unchecked")
	@Override
	public int compareTo(ChannelRequest<T> o) {
		int order = 0;
		if (request instanceof Comparable<?> && o.request instanceof Comparable<?>) {
			order = ((Comparable<T>) request).compareTo(o.request);
		}
		return order != 0 ? order : Long.compare(number, o.number);
	}

}
