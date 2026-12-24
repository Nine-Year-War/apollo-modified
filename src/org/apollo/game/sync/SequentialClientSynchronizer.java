package org.apollo.game.sync;

import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.GameService;
import org.apollo.game.model.Player;
import org.apollo.game.model.World;
import org.apollo.game.sync.task.PlayerSynchronizationTask;
import org.apollo.game.sync.task.PostPlayerSynchronizationTask;
import org.apollo.game.sync.task.PrePlayerSynchronizationTask;
import org.apollo.game.sync.task.SynchronizationTask;
import org.apollo.util.CharacterRepository;

/**
 * An implementation of {@link ClientSynchronizer} which runs in a single
 * thread (the {@link GameService} thread from which this is called). Each
 * client is processed sequentially. Therefore this class will work well on
 * machines with a single core/processor. The {@link ParallelClientSynchronizer}
 * will work better on machines with multiple cores/processors, however, both
 * classes will work.
 * @author Graham
 */
public final class SequentialClientSynchronizer extends ClientSynchronizer {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(SequentialClientSynchronizer.class.getName());

	@Override
	public void synchronize() {
		CharacterRepository<Player> players = World.getWorld().getPlayerRepository();
		synchronize(players, PrePlayerSynchronizationTask::new);
		synchronize(players, PlayerSynchronizationTask::new);
		synchronize(players, PostPlayerSynchronizationTask::new);
	}

	/**
	 * Does one phase of the synchronization for every player.
	 * @param players The players.
	 * @param phase Makes the phase's task for a player.
	 */
	private static void synchronize(CharacterRepository<Player> players, Function<Player, SynchronizationTask> phase) {
		for (Player player : players) {
			try {
				phase.apply(player).run();
			} catch (Throwable t) { // even an Error: it must not cost the players after this one
				logger.log(Level.SEVERE, "Unable to synchronize " + player + ".", t);
			}
		}
	}

}
