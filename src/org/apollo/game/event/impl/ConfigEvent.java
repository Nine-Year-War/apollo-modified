package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to set one of its config values (also called
 * varps or settings). Interfaces read them to decide what to show: the
 * selected attack style, the special attack bar and auto retaliate are
 * configs, for example.
 * <p>
 * The client switches some of them itself when their button is clicked, before
 * it tells the server. Whatever handles such a button must answer with this
 * event, whether it agrees or not. The last value sent is the one the client is
 * put back to if a click is lost (see {@code GameSession}).
 */
public final class ConfigEvent extends Event {

	/**
	 * The config's id.
	 */
	private final int id;

	/**
	 * The value.
	 */
	private final int value;

	/**
	 * Creates the config event.
	 * @param id The config's id.
	 * @param value The value.
	 */
	public ConfigEvent(int id, int value) {
		this.id = id;
		this.value = value;
	}

	/**
	 * Gets the config's id.
	 * @return The id.
	 */
	public int getId() {
		return id;
	}

	/**
	 * Gets the value.
	 * @return The value.
	 */
	public int getValue() {
		return value;
	}

}
