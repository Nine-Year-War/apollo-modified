package org.apollo;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.event.Event;
import org.apollo.game.event.impl.PlayerSynchronizationEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.sync.ClientSynchronizer;
import org.apollo.game.sync.ParallelClientSynchronizer;
import org.apollo.game.sync.SequentialClientSynchronizer;
import org.apollo.net.meta.PacketMetaDataGroup;
import org.apollo.net.release.EventEncoder;
import org.apollo.net.release.Release;
import org.apollo.net.session.GameSession;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import io.netty.channel.embedded.EmbeddedChannel;

/**
 * Tests both {@link ClientSynchronizer}s with a client that cannot be
 * synchronized: the others are.
 */
@Timeout(20)
public final class TestSynchronizers {

	/**
	 * The player whose client nothing can be sent to, and one after them.
	 */
	private final Player hopeless = new Player(new PlayerCredentials("hopeless", "pw", 0, 0), new Position(3222, 3222)),
			other = new Player(new PlayerCredentials("other", "pw", 0, 0), new Position(3222, 3222));

	/**
	 * The loggers of what is made to go wrong, quiet for the test.
	 */
	private final List<Logger> loggers = List.of(Logger.getLogger(ClientSynchronizer.class.getPackageName()),
			Logger.getLogger(ClientSynchronizer.class.getPackageName() + ".task"));

	/**
	 * Puts both in the world.
	 */
	@BeforeEach
	public void start() {
		loggers.forEach(logger -> logger.setLevel(Level.OFF));
		Release mute = new Release(317, PacketMetaDataGroup.createFromArray(new int[256])) {

			@Override
			public <E extends Event> EventEncoder<E> getEventEncoder(Class<E> type) {
				throw new NoSuchMethodError("encoding, for this test");
			}

		};
		ServerConfig config = new ServerConfig(317, 377, 1, 2, 3, 0, null);
		hopeless.setSession(new GameSession(new EmbeddedChannel(), new ServerContext(mute, config, new ServiceManager(new Service[0])), hopeless), false);
		World.getWorld().register(hopeless);
		World.getWorld().register(other);
		assertTrue(hopeless.getIndex() < other.getIndex(), "the hopeless one is first");
	}

	/**
	 * Takes them out again.
	 */
	@AfterEach
	public void end() {
		World.getWorld().unregister(hopeless);
		World.getWorld().unregister(other);
		loggers.forEach(logger -> logger.setLevel(null));
	}

	/**
	 * Tests synchronizing on many threads.
	 */
	@Test
	public void testParallel() {
		check(new ParallelClientSynchronizer());
	}

	/**
	 * Tests synchronizing on one.
	 */
	@Test
	public void testSequential() {
		check(new SequentialClientSynchronizer());
	}

	/**
	 * Tests that the other player is synchronized, tick after tick.
	 * @param synchronizer Does it.
	 */
	private void check(ClientSynchronizer synchronizer) {
		SentEvents.take(other);
		for (int tick = 1; tick <= 3; tick++) {
			synchronizer.synchronize();
			assertTrue(SentEvents.take(other).stream().anyMatch(PlayerSynchronizationEvent.class::isInstance), "on tick " + tick);
		}
	}

}
