package org.apollo.game.sync;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Phaser;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.GameService;
import org.apollo.game.model.Player;
import org.apollo.game.model.World;
import org.apollo.game.sync.task.PhasedSynchronizationTask;
import org.apollo.game.sync.task.PlayerSynchronizationTask;
import org.apollo.game.sync.task.PostPlayerSynchronizationTask;
import org.apollo.game.sync.task.PrePlayerSynchronizationTask;
import org.apollo.game.sync.task.SynchronizationTask;
import org.apollo.util.CharacterRepository;
import org.apollo.util.NamedThreadFactory;

/**
 * An implementation of {@link ClientSynchronizer} which runs in a thread pool.
 * A {@link Phaser} is used to ensure that the synchronization is complete,
 * allowing control to return to the {@link GameService} that started the
 * synchronization. This class will scale well with machines that have multiple
 * cores/processors. The {@link SequentialClientSynchronizer} will work better
 * on machines with a single core/processor, however, both classes will work.
 * @author Graham
 */
public final class ParallelClientSynchronizer extends ClientSynchronizer {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(ParallelClientSynchronizer.class.getName());

	/**
	 * The executor service.
	 */
	private final ExecutorService executor;

	/**
	 * The phaser.
	 */
	private final Phaser phaser = new Phaser(1);

	/**
	 * Creates the parallel client synchronizer backed by a thread pool with a
	 * number of threads equal to the number of processing cores available
	 * (this is found by the {@link Runtime#availableProcessors()} method.
	 */
	public ParallelClientSynchronizer() {
		this(Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors(), new NamedThreadFactory("ClientSynchronizer")));
	}

	/**
	 * Creates the parallel client synchronizer backed by an executor.
	 * @param executor The executor.
	 */
	ParallelClientSynchronizer(ExecutorService executor) {
		this.executor = executor;
	}

	@Override
	public void synchronize() {
		CharacterRepository<Player> players = World.getWorld().getPlayerRepository();
		synchronize(players, PrePlayerSynchronizationTask::new);
		synchronize(players, PlayerSynchronizationTask::new);
		synchronize(players, PostPlayerSynchronizationTask::new);
	}

	/**
	 * Does one phase of the synchronization for every player, and waits for
	 * all of it to be done.
	 * @param players The players.
	 * @param phase Makes the phase's task for a player.
	 */
	private void synchronize(CharacterRepository<Player> players, Function<Player, SynchronizationTask> phase) {
		for (Player player : players) {
			// only what has been handed out may be waited for: waiting for
			// anything else would never end, with the game's lock held
			phaser.register();
			try {
				executor.execute(new PhasedSynchronizationTask(phaser, phase.apply(player)));
			} catch (Throwable t) { // there may be no memory left for it, or for a thread
				phaser.arriveAndDeregister();
				logger.log(Level.SEVERE, "Unable to synchronize " + player + ".", t);
			}
		}
		phaser.arriveAndAwaitAdvance();
	}

}
