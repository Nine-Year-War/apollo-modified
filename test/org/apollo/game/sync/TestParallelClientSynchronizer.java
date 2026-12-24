package org.apollo.game.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Tests the {@link ParallelClientSynchronizer}.
 */
public final class TestParallelClientSynchronizer {

	/**
	 * Hands work to other threads, except that one piece of it cannot be, as
	 * when there is no memory left for it or for a thread to do it.
	 */
	private static final class FailingExecutor extends AbstractExecutorService {

		/**
		 * The threads.
		 */
		private final ExecutorService threads = Executors.newFixedThreadPool(2);

		/**
		 * Which piece of work fails, counting from 1, and how many there have
		 * been.
		 */
		private int failing, count;

		@Override
		public void execute(Runnable work) {
			if (++count == failing) {
				throw new InternalError("no thread to be had, for this test");
			}
			threads.execute(work);
		}

		@Override
		public void shutdown() {
			threads.shutdown();
		}

		@Override
		public List<Runnable> shutdownNow() {
			return threads.shutdownNow();
		}

		@Override
		public boolean isShutdown() {
			return threads.isShutdown();
		}

		@Override
		public boolean isTerminated() {
			return threads.isTerminated();
		}

		@Override
		public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
			return threads.awaitTermination(timeout, unit);
		}

	}

	/**
	 * How many players are in the world.
	 */
	private static final int PLAYERS = 4;

	/**
	 * The players.
	 */
	private final List<Player> players = new ArrayList<>();

	/**
	 * What does the work.
	 */
	private final FailingExecutor executor = new FailingExecutor();

	/**
	 * The logger of what is made to go wrong, quiet for the test.
	 */
	private final Logger logger = Logger.getLogger(ParallelClientSynchronizer.class.getName());

	/**
	 * Puts the players in the world.
	 */
	@BeforeEach
	public void start() {
		logger.setLevel(Level.OFF);
		for (int i = 0; i < PLAYERS; i++) {
			Player player = new Player(new PlayerCredentials("sync" + i, "pw", 0, 0), new Position(3222, 3222));
			World.getWorld().register(player);
			players.add(player);
		}
	}

	/**
	 * Takes them out again.
	 */
	@AfterEach
	public void end() {
		players.forEach(World.getWorld()::unregister);
		executor.shutdownNow();
		logger.setLevel(null);
	}

	/**
	 * Tests every piece of a tick's work failing to be handed out, one at a
	 * time: that tick goes on without it, and so does the next. (It used to
	 * wait for ever for the pieces nobody was doing, with the game's lock
	 * held.)
	 */
	@Test
	@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	public void testWorkThatCannotBeHandedOut() {
		ParallelClientSynchronizer synchronizer = new ParallelClientSynchronizer(executor);
		int pieces = 3 * PLAYERS; // before, during and after, for each
		for (int piece = 1; piece <= pieces; piece++) {
			executor.count = 0;
			executor.failing = piece;
			synchronizer.synchronize();
			assertEquals(pieces, executor.count, "the others were all handed out, without piece " + piece);

			executor.count = 0;
			executor.failing = 0;
			synchronizer.synchronize();
			assertEquals(pieces, executor.count, "and all of them on the next tick");
		}
	}

}
