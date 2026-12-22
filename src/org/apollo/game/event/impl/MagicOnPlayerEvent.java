package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent when a player casts a spell on another player: a spell
 * chosen on the spellbook (one whose option is "Cast on"), then the player
 * clicked.
 */
public final class MagicOnPlayerEvent extends Event {

	/**
	 * The index of the player the spell was cast on.
	 */
	private final int index;

	/**
	 * The spell: the id of its button on the spellbook.
	 */
	private final int spellId;

	/**
	 * Creates the magic on player event.
	 * @param index The index of the player the spell was cast on.
	 * @param spellId The id of the spell's button on the spellbook.
	 */
	public MagicOnPlayerEvent(int index, int spellId) {
		this.index = index;
		this.spellId = spellId;
	}

	/**
	 * Gets the index of the player the spell was cast on.
	 * @return The player's index.
	 */
	public int getIndex() {
		return index;
	}

	/**
	 * Gets the spell: the id of its button on the spellbook.
	 * @return The spell's id.
	 */
	public int getSpellId() {
		return spellId;
	}

}
