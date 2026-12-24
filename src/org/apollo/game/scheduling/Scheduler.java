package org.apollo.game.scheduling;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A class which manages {@link ScheduledTask}s.
 * @author Graham
 */
public final class Scheduler {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(Scheduler.class.getName());

	/**
	 * Sorts tasks into the order they run in this pulse.
	 */
	private static final Comparator<ScheduledTask> BY_ORDER = Comparator.comparingInt(ScheduledTask::getCurrentOrder);

	/**
	 * A queue of new tasks that should be added. Tasks are scheduled from
	 * other threads too (e.g. when a player is loaded at login), so the queue
	 * is concurrent.
	 */
	private final Queue<ScheduledTask> newTasks = new ConcurrentLinkedQueue<>();

	/**
	 * A list of currently active tasks.
	 */
	private final List<ScheduledTask> tasks = new ArrayList<>();

	/**
	 * Schedules a new task.
	 * @param task The task to schedule.
	 */
	public void schedule(ScheduledTask task) {
		newTasks.add(task);
	}

	/**
	 * Called every pulse: executes tasks that are still pending, adds new
	 * tasks and stops old tasks. A task that fails (a plugin's mistake, say)
	 * is stopped and forgotten. It must not stop the others, or the rest of
	 * the pulse, from running: it would fail again every pulse, and nothing
	 * after it would ever run.
	 */
	public void pulse() {
		ScheduledTask task;
		while ((task = newTasks.poll()) != null) {
			tasks.add(task);
		}

		// each is asked for its order before any is moved: a task that failed
		// halfway through sorting could leave others twice in the list, or not
		// in it at all
		forEach(ScheduledTask::updateCurrentOrder);

		// stable, and close to linear when the order has not changed since
		// the last pulse, which is almost every pulse
		tasks.sort(BY_ORDER);

		forEach(ScheduledTask::pulse);
	}

	/**
	 * Does something with every task, in order, and forgets those that have
	 * stopped or fail.
	 * @param step What to do.
	 */
	private void forEach(Consumer<ScheduledTask> step) {
		for (Iterator<ScheduledTask> it = tasks.iterator(); it.hasNext(); ) {
			ScheduledTask task = it.next();
			try {
				step.accept(task);
				if (!task.isRunning()) {
					it.remove();
				}
			} catch (Throwable t) { // even an Error: a plugin that recurses for ever
				it.remove();
				logger.log(Level.SEVERE, "Error executing task " + task.getClass().getName() + ", stopping it.", t);
				stop(task);
			}
		}
	}

	/**
	 * Stops a task that has failed, which may fail as well.
	 * @param task The task.
	 */
	private static void stop(ScheduledTask task) {
		try {
			task.stop();
		} catch (Throwable t) {
			logger.log(Level.SEVERE, "Error stopping task " + task.getClass().getName() + ".", t);
		}
	}

}
