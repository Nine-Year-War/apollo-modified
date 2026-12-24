package org.apollo.update;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

import org.apollo.game.model.WorldConstants;
import org.apollo.net.codec.jaggrab.JagGrabRequest;
import org.apollo.net.codec.update.OnDemandRequest;

import io.netty.channel.Channel;
import io.netty.handler.codec.http.HttpRequest;
import io.netty.util.Attribute;
import io.netty.util.AttributeKey;

/**
 * A class which dispatches requests to worker threads.
 * @author Graham
 */
public final class UpdateDispatcher {

	/**
	 * The maximum size of a queue before requests are rejected. A client asks
	 * for up to ten files at a time, so this lets everyone load at once, as
	 * they do after a restart.
	 */
	private static final int MAXIMUM_QUEUE_SIZE = 10 * WorldConstants.MAXIMUM_PLAYERS;

	/**
	 * How many files one client may be waiting for, so that nobody has to
	 * wait for all that another can think of asking. The real client asks for
	 * twenty before it has any of them.
	 */
	private static final int MAXIMUM_WAITING = 50;

	/**
	 * The channel attribute holding how many files its client is waiting for.
	 */
	private static final AttributeKey<AtomicInteger> WAITING = AttributeKey.valueOf("apollo.files_waiting");

	/**
	 * A queue for pending 'on-demand' requests.
	 */
	private final BlockingQueue<ChannelRequest<OnDemandRequest>> onDemandQueue = new PriorityBlockingQueue<ChannelRequest<OnDemandRequest>>();

	/**
	 * A queue for pending JAGGRAB requests.
	 */
	private final BlockingQueue<ChannelRequest<JagGrabRequest>> jagGrabQueue = new LinkedBlockingQueue<ChannelRequest<JagGrabRequest>>();

	/**
	 * A queue for pending HTTP requests.
	 */
	private final BlockingQueue<ChannelRequest<HttpRequest>> httpQueue = new LinkedBlockingQueue<ChannelRequest<HttpRequest>>();

	/**
	 * Gets the next 'on-demand' request from the queue, blocking if none are
	 * available.
	 * @return The 'on-demand' request.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	ChannelRequest<OnDemandRequest> nextOnDemandRequest() throws InterruptedException {
		ChannelRequest<OnDemandRequest> request = onDemandQueue.take();
		getWaiting(request.getChannel()).decrementAndGet();
		return request;
	}

	/**
	 * Gets the next JAGGRAB request from the queue, blocking if none are
	 * available.
	 * @return The JAGGRAB request.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	ChannelRequest<JagGrabRequest> nextJagGrabRequest() throws InterruptedException {
		return jagGrabQueue.take();
	}

	/**
	 * Gets the next HTTP request from the queue, blocking if none are
	 * available.
	 * @return The HTTP request.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	ChannelRequest<HttpRequest> nextHttpRequest() throws InterruptedException {
		return httpQueue.take();
	}

	/**
	 * Dispatches an 'on-demand' request. If the client is waiting for too
	 * many files already, or everyone together is, nothing comes of it: the
	 * client asks again, a second later, for a file it has not been sent.
	 * @param channel The channel.
	 * @param request The request.
	 */
	public void dispatch(Channel channel, OnDemandRequest request) {
		AtomicInteger waiting = getWaiting(channel);
		if (waiting.get() >= MAXIMUM_WAITING || onDemandQueue.size() >= MAXIMUM_QUEUE_SIZE) {
			return;
		}
		waiting.incrementAndGet(); // first: it may be served as soon as it is added
		onDemandQueue.add(new ChannelRequest<OnDemandRequest>(channel, request));
	}

	/**
	 * Gets how many files a client is waiting for.
	 * @param channel The client's channel.
	 * @return The number, to be changed as they come and go.
	 */
	private static AtomicInteger getWaiting(Channel channel) {
		Attribute<AtomicInteger> attribute = channel.attr(WAITING);
		AtomicInteger waiting = attribute.get();
		if (waiting == null) {
			AtomicInteger none = new AtomicInteger();
			waiting = attribute.setIfAbsent(none);
			if (waiting == null) {
				waiting = none;
			}
		}
		return waiting;
	}

	/**
	 * Dispatches a JAGGRAB request.
	 * @param channel The channel.
	 * @param request The request.
	 */
	public void dispatch(Channel channel, JagGrabRequest request) {
		if (jagGrabQueue.size() >= MAXIMUM_QUEUE_SIZE) {
			channel.close();
			return;
		}
		jagGrabQueue.add(new ChannelRequest<JagGrabRequest>(channel, request));
	}

	/**
	 * Dispatches a HTTP request.
	 * @param channel The channel.
	 * @param request The request.
	 */
	public void dispatch(Channel channel, HttpRequest request) {
		if (httpQueue.size() >= MAXIMUM_QUEUE_SIZE) {
			channel.close();
			return;
		}
		httpQueue.add(new ChannelRequest<HttpRequest>(channel, request));
	}

}
