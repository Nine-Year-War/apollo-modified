package org.apollo.update;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Tests the threads that serve files.
 */
public final class TestRequestWorker {

	/**
	 * The requests waiting.
	 */
	private final BlockingQueue<ChannelRequest<String>> requests = new LinkedBlockingQueue<>();

	/**
	 * The requests that have been served.
	 */
	private final BlockingQueue<String> served = new LinkedBlockingQueue<>();

	/**
	 * The worker: serves any request but a bad one.
	 */
	private final RequestWorker<String, Object> worker = new RequestWorker<>(null, null) {

		@Override
		protected ChannelRequest<String> nextRequest(UpdateDispatcher dispatcher) throws InterruptedException {
			return requests.take();
		}

		@Override
		protected void service(Object provider, Channel channel, String request) {
			if (request.equals("bad")) {
				throw new OutOfMemoryError("for this test");
			}
			served.add(request);
		}

	};

	/**
	 * The worker's thread.
	 */
	private final Thread thread = new Thread(worker);

	/**
	 * Starts the worker.
	 */
	private void start() {
		thread.setDaemon(true);
		thread.setUncaughtExceptionHandler((failed, error) -> served.add("the thread ended: " + error));
		thread.start();
	}

	/**
	 * Stops the worker.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@AfterEach
	public void stop() throws InterruptedException {
		worker.stop();
		thread.interrupt();
		thread.join();
	}

	/**
	 * Tests a request that fails as badly as it can, as when memory runs out:
	 * its client is cut off, and the thread goes on to the next.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	@Timeout(10)
	public void testErrors() throws InterruptedException {
		start();
		EmbeddedChannel bad = new EmbeddedChannel(), good = new EmbeddedChannel();
		requests.add(new ChannelRequest<>(bad, "bad"));
		requests.add(new ChannelRequest<>(good, "good"));
		assertEquals("good", served.take());
		bad.runPendingTasks();
		assertFalse(bad.isOpen());
		assertTrue(good.isOpen());
	}

	/**
	 * Tests a client that has too much waiting for it already: it is cut off,
	 * and what it asked for is not read for nothing.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	@Timeout(10)
	public void testSlowClients() throws InterruptedException {
		start();
		EmbeddedChannel slow = new EmbeddedChannel(), good = new EmbeddedChannel();
		slow.config().setWriteBufferWaterMark(new WriteBufferWaterMark(500, 1000));
		slow.write(Unpooled.buffer().writeZero(2000));
		requests.add(new ChannelRequest<>(slow, "for the slow one"));
		requests.add(new ChannelRequest<>(good, "good"));
		assertEquals("good", served.take());
		slow.runPendingTasks();
		assertFalse(slow.isOpen());
		assertTrue(good.isOpen());
	}

}
