package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to show how much run energy the player has
 * left, on the player controls tab.
 */
public final class UpdateRunEnergyEvent extends Event {

	/**
	 * The energy, in percent.
	 */
	private final int energy;

	/**
	 * Creates the update run energy event.
	 * @param energy The energy, in percent, from 0 to 100.
	 */
	public UpdateRunEnergyEvent(int energy) {
		this.energy = energy;
	}

	/**
	 * Gets the energy.
	 * @return The energy, in percent.
	 */
	public int getEnergy() {
		return energy;
	}

}
