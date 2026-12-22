package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent when a player casts a spell on an object (charging an orb at
 * an obelisk). The client starts walking the player to the object as it
 * sends this; the plane is the player's own.
 */
public final class MagicOnObjectEvent extends Event {

	/**
	 * The object's id.
	 */
	private final int id;

	/**
	 * The coordinates of the object's tile.
	 */
	private final int x, y;

	/**
	 * The spell: the id of its button on the spellbook.
	 */
	private final int spellId;

	/**
	 * Creates the magic on object event.
	 * @param id The object's id.
	 * @param x The x coordinate of its tile.
	 * @param y The y coordinate of its tile.
	 * @param spellId The id of the spell's button on the spellbook.
	 */
	public MagicOnObjectEvent(int id, int x, int y, int spellId) {
		this.id = id;
		this.x = x;
		this.y = y;
		this.spellId = spellId;
	}

	/**
	 * Gets the object's id.
	 * @return The id.
	 */
	public int getId() {
		return id;
	}

	/**
	 * Gets the x coordinate of the object's tile.
	 * @return The x coordinate.
	 */
	public int getX() {
		return x;
	}

	/**
	 * Gets the y coordinate of the object's tile.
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
