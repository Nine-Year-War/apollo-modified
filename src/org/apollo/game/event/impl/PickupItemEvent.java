package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent when a player takes an item from the ground ("Take"). The
 * client walks the player there itself; the plane is the player's own.
 */
public final class PickupItemEvent extends Event {

	/**
	 * The item's id.
	 */
	private final int id;

	/**
	 * The tile's coordinates.
	 */
	private final int x, y;

	/**
	 * Creates the pickup item event.
	 * @param id The item's id.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 */
	public PickupItemEvent(int id, int x, int y) {
		this.id = id;
		this.x = x;
		this.y = y;
	}

	/**
	 * Gets the item's id.
	 * @return The id.
	 */
	public int getId() {
		return id;
	}

	/**
	 * Gets the tile's x coordinate.
	 * @return The x coordinate.
	 */
	public int getX() {
		return x;
	}

	/**
	 * Gets the tile's y coordinate.
	 * @return The y coordinate.
	 */
	public int getY() {
		return y;
	}

}
