package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to open an interface in place of the chat box,
 * such as a question with answers to click. The client closes any window.
 */
public final class OpenDialogueEvent extends Event {

	/**
	 * The interface's id.
	 */
	private final int interfaceId;

	/**
	 * Creates the event.
	 * @param interfaceId The interface's id.
	 */
	public OpenDialogueEvent(int interfaceId) {
		this.interfaceId = interfaceId;
	}

	/**
	 * Gets the interface's id.
	 * @return The id.
	 */
	public int getInterfaceId() {
		return interfaceId;
	}

}
