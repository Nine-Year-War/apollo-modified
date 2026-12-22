package org.apollo.game.event.impl;

import org.apollo.game.event.Event;
import org.apollo.game.model.Position;

/**
 * An event telling a client to forget every item it shows on the ground in
 * one region (an 8 by 8 zone) of its loaded map, on the plane it is on, so
 * that what lies there can be sent afresh.
 */
public final class ClearRegionEvent extends Event {

	/**
	 * The position the client's loaded map is built around.
	 */
	private final Position base;

	/**
	 * The south-west tile of the region.
	 */
	private final Position region;

	/**
	 * Creates the clear region event.
	 * @param base The position the client's loaded map is built around (the
	 *     player's last known region).
	 * @param region The south-west tile of the region.
	 */
	public ClearRegionEvent(Position base, Position region) {
		this.base = base;
		this.region = region;
	}

	/**
	 * Gets the position the client's loaded map is built around.
	 * @return The position.
	 */
	public Position getBase() {
		return base;
	}

	/**
	 * Gets the south-west tile of the region.
	 * @return The tile.
	 */
	public Position getRegion() {
		return region;
	}

}
