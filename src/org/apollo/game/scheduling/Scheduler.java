package org.apollo.game.scheduling;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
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
	 * Sorts tasks into the order they run in (see {@link ScheduledTask#getOrder()}).
	 */
	private static final Comparator<ScheduledTask> BY_ORDER = Comparator.comparingInt(ScheduledTask::getOrder);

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
	 * tasks and stops old tasks.
	 */
	public void pulse() {
		ScheduledTask task;
		while ((task = newTasks.poll()) != null) {
			tasks.add(task);
		}

		// stable, and close to linear when the order has not changed since
		// the last pulse, which is almost every pulse
		tasks.sort(BY_ORDER);

		for (Iterator<ScheduledTask> it = tasks.iterator(); it.hasNext(); ) {
			task = it.next();
			try {
				task.pulse();
			} catch (Throwable t) {
				// a failing task (e.g. a plugin bug) must not stop the other
				// tasks, or the rest of the pulse, from running; errors too (a
				// plugin that recurses for ever), or the task would fail again
				// every pulse and nothing after it would ever run
				logger.log(Level.SEVERE, "Error executing task " + task + ", stopping it.", t);
				task.stop();
			}
			if (!task.isRunning()) {
				it.remove();
			}
		}
	}

}
