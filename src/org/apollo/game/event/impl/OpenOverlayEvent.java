package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to lay an interface over the game screen, which
 * the player can still play through (the Wilderness level, say), or to take it
 * away.
 */
public final class OpenOverlayEvent extends Event {

	/**
	 * The interface id that takes the overlay away.
	 */
	public static final int NONE = -1;

	/**
	 * The interface's id, or {@link #NONE}.
	 */
	private final int interfaceId;

	/**
	 * Creates the open overlay event.
	 * @param interfaceId The interface's id, or {@link #NONE}.
	 */
	public OpenOverlayEvent(int interfaceId) {
		this.interfaceId = interfaceId;
	}

	/**
	 * Gets the interface's id.
	 * @return The id, or {@link #NONE}.
	 */
	public int getInterfaceId() {
		return interfaceId;
	}

}
