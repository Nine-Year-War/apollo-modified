package org.apollo.net.codec.update;

import static org.junit.jupiter.api.Assertions.*;

import java.util.PriorityQueue;

import org.apollo.fs.FileDescriptor;
import org.apollo.net.codec.update.OnDemandRequest.Priority;
import org.apollo.update.ChannelRequest;
import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * A test for the {@link UpdateDecoder} class and the order its requests are
 * served in.
 */
public final class TestUpdateDecoder {

	/**
	 * Tests requests as the client sends them: the cache index less one, the
	 * file and how urgent it is.
	 */
	@Test
	public void testRequests() {
		EmbeddedChannel channel = new EmbeddedChannel(new UpdateDecoder());
		channel.writeInbound(Unpooled.wrappedBuffer(new byte[] { 3, 1, 2, 2, 0, 0 })); // and the start of another
		OnDemandRequest request = channel.readInbound();
		assertEquals(4, request.getFileDescriptor().getType());
		assertEquals(0x102, request.getFileDescriptor().getFile());
		assertEquals(Priority.HIGH, request.getPriority());
		assertNull(channel.readInbound());

		channel.writeInbound(Unpooled.wrappedBuffer(new byte[] { 5, 0 }));
		request = channel.readInbound();
		assertEquals(1, request.getFileDescriptor().getType());
		assertEquals(5, request.getFileDescriptor().getFile());
		assertEquals(Priority.LOW, request.getPriority());
		assertFalse(channel.finish());
	}

	/**
	 * Tests the request for nothing an idle client sends every 10 seconds: it
	 * must not be answered, nor close the connection.
	 */
	@Test
	public void testHeartbeat() {
		EmbeddedChannel channel = new EmbeddedChannel(new UpdateDecoder());
		channel.writeInbound(Unpooled.wrappedBuffer(new byte[] { 0, 0, 0, 10, 1, 0, 7, 1 }));
		OnDemandRequest request = channel.readInbound();
		assertEquals(7, request.getFileDescriptor().getFile(), "the request after it");
		assertNull(channel.readInbound());
		assertTrue(channel.isOpen());
	}

	/**
	 * Tests that what a client is waiting for is served before what it asks
	 * for in its spare time.
	 */
	@Test
	public void testUrgentFirst() {
		Priority[] asked = { Priority.LOW, Priority.HIGH, Priority.MEDIUM, Priority.HIGH, Priority.LOW, Priority.HIGH, Priority.MEDIUM };
		PriorityQueue<ChannelRequest<OnDemandRequest>> queue = new PriorityQueue<>();
		for (int file = 0; file < asked.length; file++) {
			queue.add(new ChannelRequest<>(null, new OnDemandRequest(new FileDescriptor(1, file), asked[file])));
		}
		for (int file : new int[] { 1, 3, 5, 2, 6, 0, 4 }) { // as urgent: in the order they were asked for
			assertEquals(file, queue.poll().getRequest().getFileDescriptor().getFile());
		}
	}

}
