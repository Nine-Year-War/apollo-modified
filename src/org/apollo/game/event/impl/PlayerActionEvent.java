package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An {@link Event} sent when a player selects one of the right-click options
 * shown on another player (e.g. "Attack"). The options are set with
 * {@link SetPlayerActionEvent}.
 */
public final class PlayerActionEvent extends Event {

	/**
	 * The option slot, from 1 to 5.
	 */
	private final int option;

	/**
	 * The index of the player the option was used on.
	 */
	private final int index;

	/**
	 * Creates the player action event.
	 * @param option The option slot, from 1 to 5.
	 * @param index The index of the player the option was used on.
	 */
	public PlayerActionEvent(int option, int index) {
		this.option = option;
		this.index = index;
	}

	/**
	 * Gets the option slot.
	 * @return The option slot, from 1 to 5.
	 */
	public int getOption() {
		return option;
	}

	/**
	 * Gets the index of the player the option was used on.
	 * @return The player's index.
	 */
	public int getIndex() {
		return index;
	}

}
