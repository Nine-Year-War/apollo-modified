package org.apollo.game.scheduling;

/**
 * A game-related task that is scheduled to run in the future.
 * @author Graham
 */
public abstract class ScheduledTask {

	/**
	 * A flag indicating if the task is running.
	 */
	private boolean running = true;

	/**
	 * The delay between executions of the task, in pulses.
	 */
	private int delay;

	/**
	 * The number of pulses to skip before the task is next executed.
	 */
	private int pulses;

	/**
	 * Where this task runs within the current pulse.
	 */
	private int currentOrder;

	/**
	 * Creates a new scheduled task.
	 * @param delay The delay between executions of the task, in pulses.
	 * @param immediate A flag indicating if this task should (for the first
	 * execution) be ran immediately, or after the {@code delay}.
	 * <p>
	 * A task runs every {@code delay} pulses (0 also means every pulse). The
	 * first pulse is the one in the tick the task is scheduled: an immediate
	 * task first runs then, any other {@code delay} pulses later.
	 * @throws IllegalArgumentException if the delay is negative.
	 */
	public ScheduledTask(int delay, boolean immediate) {
		setDelay(delay);
		this.pulses = immediate ? 0 : delay;
	}

	/**
	 * Checks if this task is running.
	 * @return {@code true} if so, {@code false} if not.
	 */
	public final boolean isRunning() {
		return running;
	}

	/**
	 * Sets the delay.
	 * @param delay The delay.
	 * @throws IllegalArgumentException if the delay is less than or equal to
	 * zero.
	 */
	public final void setDelay(int delay) {
		if (delay < 0) {
			throw new IllegalArgumentException();
		}
		this.delay = delay;
	}

	/**
	 * Stops the task.
	 */
	public void stop() {
		running = false;
	}

	/**
	 * Pulses this task: updates the delay and calls {@link #execute()} if
	 * necessary.
	 */
	final void pulse() {
		if (!running) {
			return;
		}
		if (pulses > 0) {
			pulses--;
			return;
		}
		execute();
		pulses = delay - 1;
	}

	/**
	 * Asks this task where it runs within the current pulse.
	 */
	final void updateCurrentOrder() {
		currentOrder = getOrder();
	}

	/**
	 * Gets where this task runs within the current pulse: what
	 * {@link #getOrder()} said when the pulse began.
	 * @return The order.
	 */
	final int getCurrentOrder() {
		return currentOrder;
	}

	/**
	 * Executes this task.
	 */
	public abstract void execute();

	/**
	 * Gets where this task runs within a pulse: tasks run in ascending
	 * order, and tasks with the same order in the order they were scheduled.
	 * Tasks run at 0 unless they say otherwise; players' actions run after
	 * them, in PID order (see {@code Action}).
	 * @return The order.
	 */
	public int getOrder() {
		return 0;
	}

}
