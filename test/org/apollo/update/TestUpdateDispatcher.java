package org.apollo.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apollo.fs.FileDescriptor;
import org.apollo.game.model.WorldConstants;
import org.apollo.net.codec.update.OnDemandRequest;
import org.apollo.net.codec.update.OnDemandRequest.Priority;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import io.netty.channel.embedded.EmbeddedChannel;

/**
 * Tests the {@link UpdateDispatcher}: how much of its queue one client may
 * take up.
 */
@Timeout(20)
public final class TestUpdateDispatcher {

	/**
	 * How many files the real client asks for before it has any of them.
	 */
	private static final int FILES_AT_ONCE = 20;

	/**
	 * The dispatcher.
	 */
	private final UpdateDispatcher dispatcher = new UpdateDispatcher();

	/**
	 * Makes a request.
	 * @param file The file.
	 * @return The request.
	 */
	private static OnDemandRequest request(int file) {
		return new OnDemandRequest(new FileDescriptor(1, file), Priority.HIGH);
	}

	/**
	 * Tests a client that asks for files without end: another waits for no
	 * more than a few of them, and the first is not cut off, for the real
	 * client asks again for a file it is not sent.
	 * @throws InterruptedException if the thread is interrupted.
	 */
	@Test
	public void testOneClientsShare() throws InterruptedException {
		EmbeddedChannel greedy = new EmbeddedChannel(), other = new EmbeddedChannel();
		for (int file = 0; file < 10_000; file++) {
			dispatcher.dispatch(greedy, request(file));
		}
		dispatcher.dispatch(other, request(0));

		int before = 0;
		while (dispatcher.nextOnDemandRequest().getChannel() != other) {
			before++;
		}
		assertTrue(before >= 2 * FILES_AT_ONCE && before <= 5 * FILES_AT_ONCE, before + " of the greedy one's are served first");
		assertTrue(greedy.isOpen());

		for (int time = 0; time < 3; time++) { // it has its share again once those are served
			for (int file = 0; file < FILES_AT_ONCE; file++) {
				dispatcher.dispatch(greedy, request(file));
			}
			for (int file = 0; file < FILES_AT_ONCE; file++) {
				ChannelRequest<OnDemandRequest> next = dispatcher.nextOnDemandRequest();
				assertSame(greedy, next.getChannel());
				assertEquals(file, next.getRequest().getFileDescriptor().getFile(), "in the order they were asked for");
			}
		}
	}

	/**
	 * Tests everyone asking for files at once, and then somebody else: they
	 * are not cut off either.
	 */
	@Test
	public void testFullQueue() {
		EmbeddedChannel channel = null;
		for (int client = 0; client < 10 * WorldConstants.MAXIMUM_PLAYERS / FILES_AT_ONCE + 10; client++) {
			channel = new EmbeddedChannel();
			for (int file = 0; file < FILES_AT_ONCE; file++) {
				dispatcher.dispatch(channel, request(file));
			}
		}
		assertTrue(channel.isOpen());
	}

}
