package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to show, or hide, the crossed swords in the
 * corner of the game screen that mark a multi-way combat area.
 */
public final class MultiCombatEvent extends Event {

	/**
	 * Whether the swords show.
	 */
	private final boolean multiCombat;

	/**
	 * Creates the multi-way combat event.
	 * @param multiCombat {@code true} if the player is in a multi-way combat
	 * area.
	 */
	public MultiCombatEvent(boolean multiCombat) {
		this.multiCombat = multiCombat;
	}

	/**
	 * Checks if the player is in a multi-way combat area.
	 * @return {@code true} if so.
	 */
	public boolean isMultiCombat() {
		return multiCombat;
	}

}
