package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent when a player casts a spell on an item on the ground
 * (Telekinetic Grab). The client starts walking the player to the item as it
 * sends this; the plane is the player's own.
 */
public final class MagicOnGroundItemEvent extends Event {

	/**
	 * The item's id.
	 */
	private final int id;

	/**
	 * The tile's coordinates.
	 */
	private final int x, y;

	/**
	 * The spell: the id of its button on the spellbook.
	 */
	private final int spellId;

	/**
	 * Creates the magic on ground item event.
	 * @param id The item's id.
	 * @param x The tile's x coordinate.
	 * @param y The tile's y coordinate.
	 * @param spellId The id of the spell's button on the spellbook.
	 */
	public MagicOnGroundItemEvent(int id, int x, int y, int spellId) {
		this.id = id;
		this.x = x;
		this.y = y;
		this.spellId = spellId;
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

	/**
	 * Gets the spell: the id of its button on the spellbook.
	 * @return The spell's id.
	 */
	public int getSpellId() {
		return spellId;
	}

}
