package org.apollo.game.sync.task;

import java.util.concurrent.Phaser;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A {@link SynchronizationTask} which wraps around another
 * {@link SynchronizationTask} and notifies the specified {@link Phaser} when
 * the task has completed by calling {@link Phaser#arriveAndDeregister()}.
 * <p>
 * The phaser must have already registered this task. This can be done using
 * the {@link Phaser#register()} or {@link Phaser#bulkRegister(int)} methods.
 * <p>
 * A task that fails is logged: nobody looks at the futures of tasks handed to
 * the executor, so it would otherwise fail in silence, every tick.
 * @author Graham
 */
public final class PhasedSynchronizationTask extends SynchronizationTask {

	/**
	 * The logger.
	 */
	private static final Logger logger = Logger.getLogger(PhasedSynchronizationTask.class.getName());

	/**
	 * The phaser.
	 */
	private final Phaser phaser;

	/**
	 * The task.
	 */
	private final SynchronizationTask task;

	/**
	 * Creates the phased synchronization task.
	 * @param phaser The phaser.
	 * @param task The task.
	 */
	public PhasedSynchronizationTask(Phaser phaser, SynchronizationTask task) {
		this.phaser = phaser;
		this.task = task;
	}

	@Override
	public void run() {
		try {
			task.run();
		} catch (Throwable t) {
			logger.log(Level.SEVERE, "Error in synchronization task " + task + ".", t);
		} finally {
			phaser.arriveAndDeregister();
		}
	}

}
