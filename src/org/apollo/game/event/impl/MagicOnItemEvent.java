package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent when a player casts a spell on an item they carry: a spell
 * chosen on the spellbook (one whose option is "Cast on"), then the item
 * clicked.
 */
public final class MagicOnItemEvent extends Event {

	/**
	 * The interface the item is on.
	 */
	private final int interfaceId;

	/**
	 * The item's slot.
	 */
	private final int slot;

	/**
	 * The item's id.
	 */
	private final int id;

	/**
	 * The spell: the id of its button on the spellbook.
	 */
	private final int spellId;

	/**
	 * Creates the magic on item event.
	 * @param interfaceId The interface the item is on.
	 * @param slot The item's slot.
	 * @param id The item's id.
	 * @param spellId The id of the spell's button on the spellbook.
	 */
	public MagicOnItemEvent(int interfaceId, int slot, int id, int spellId) {
		this.interfaceId = interfaceId;
		this.slot = slot;
		this.id = id;
		this.spellId = spellId;
	}

	/**
	 * Gets the interface the item is on.
	 * @return The interface's id.
	 */
	public int getInterfaceId() {
		return interfaceId;
	}

	/**
	 * Gets the item's slot.
	 * @return The slot.
	 */
	public int getSlot() {
		return slot;
	}

	/**
	 * Gets the item's id.
	 * @return The id.
	 */
	public int getId() {
		return id;
	}

	/**
	 * Gets the spell: the id of its button on the spellbook.
	 * @return The spell's id.
	 */
	public int getSpellId() {
		return spellId;
	}

}
