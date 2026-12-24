package org.apollo.game.event.handler.chain;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.event.Event;
import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.model.Player;

/**
 * A chain of event handlers: first the server's own, then those added to it,
 * the plugins'.
 * <p>
 * The server's own check an event for all that come after them (that an object
 * is where the client says, say), so nobody gets one they failed to check. A
 * plugin answers only for itself: if it fails, the plugins after it get the
 * event all the same.
 * @author Graham
 * @param <E> The type of event the handlers in this chain handle.
 */
public final class EventHandlerChain<E extends Event> {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(EventHandlerChain.class.getName());

	/**
	 * The server's own handlers.
	 */
	private final List<EventHandler<E>> handlers;

	/**
	 * The handlers added since. They are added at start-up by plugins and read
	 * on every event by the game thread, so a copy-on-write list gives
	 * lock-free reads with safe publication of newly added handlers.
	 */
	private final List<EventHandler<E>> added = new CopyOnWriteArrayList<>();

	/**
	 * Creates the event handler chain.
	 * @param handlers The server's own handlers, in the order they should be
	 * invoked.
	 */
	public EventHandlerChain(List<? extends EventHandler<E>> handlers) {
		this.handlers = List.copyOf(handlers);
	}

	/**
	 * Dynamically adds an event handler to the end of the chain.
	 * @param handler The handler.
	 */
	public void addLast(EventHandler<E> handler) {
		added.add(handler);
	}

	/**
	 * Handles the event, passing it down the chain until the chain is broken
	 * or the event reaches the end of the chain. Whatever one of the server's
	 * own handlers throws ends it there, and is thrown on. Whatever an added
	 * one throws is logged.
	 * @param player The player.
	 * @param event The event.
	 * @return {@code false} if an added handler failed.
	 */
	public boolean handle(Player player, E event) {
		final boolean[] running = new boolean[1];
		running[0] = true;

		EventHandlerContext ctx = new EventHandlerContext() {

			@Override
			public void breakHandlerChain() {
				running[0] = false;
			}

		};

		for (EventHandler<E> handler : handlers) {
			handler.handle(ctx, player, event);
			if (!running[0]) {
				return true;
			}
		}

		boolean handled = true;
		for (EventHandler<E> handler : added) {
			try {
				handler.handle(ctx, player, event);
			} catch (Throwable t) {
				// even an Error: a plugin's mistake must not cost the others
				handled = false;
				logFailure(handler, player, event, t);
			}
			if (!running[0]) {
				break;
			}
		}
		return handled;
	}

	/**
	 * Logs that an added handler failed, whatever it is: describing it, or
	 * what it threw, may go wrong as well.
	 * @param handler The handler.
	 * @param player The player.
	 * @param event The event.
	 * @param failure What it threw.
	 */
	private static void logFailure(EventHandler<?> handler, Player player, Event event, Throwable failure) {
		try {
			logger.log(Level.SEVERE, "Error handling " + event.getClass().getSimpleName() + " for " + player + " in " + handler + ".", failure);
		} catch (Throwable t) {
			logger.severe("An event handler failed, and so did describing how.");
		}
	}

}
