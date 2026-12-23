package org.apollo;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import org.apollo.game.event.Event;
import org.apollo.game.model.Player;

/**
 * What players without a client have been sent: with nobody to send it to, it
 * waits in a queue.
 */
public final class SentEvents {

	/**
	 * Takes what a player has been sent since this was last asked.
	 * @param player The player.
	 * @return The events, oldest first.
	 */
	@SuppressWarnings("unchecked")
	public static List<Event> take(Player player) {
		try {
			Field field = Player.class.getDeclaredField("queuedEvents");
			field.setAccessible(true);
			Queue<Event> queue = (Queue<Event>) field.get(player);
			List<Event> events = new ArrayList<>(queue);
			queue.clear();
			return events;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/**
	 * This class cannot be instantiated.
	 */
	private SentEvents() {

	}

}
