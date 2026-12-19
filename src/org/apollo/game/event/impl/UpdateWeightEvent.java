package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to show how much the player carries and wears,
 * on the player controls tab.
 */
public final class UpdateWeightEvent extends Event {

	/**
	 * The weight, in whole kilograms.
	 */
	private final int weight;

	/**
	 * Creates the update weight event.
	 * @param weight The weight, in whole kilograms. It can be negative.
	 */
	public UpdateWeightEvent(int weight) {
		this.weight = weight;
	}

	/**
	 * Gets the weight.
	 * @return The weight, in whole kilograms.
	 */
	public int getWeight() {
		return weight;
	}

}
