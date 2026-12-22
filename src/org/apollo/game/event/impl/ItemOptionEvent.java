package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent when a player chooses one of an item's own options (the
 * options its definition gives, such as "Bury", "Eat" or "Drop") on an
 * interface showing it, usually the inventory. Option 2 ("Wield" or "Wear")
 * arrives as an {@link EquipEvent} instead. The fifth option is "Drop" unless
 * the item names another.
 * <p>
 * These differ from the {@link ItemActionEvent}s, which are an interface's
 * options for the items it shows (the bank's "Withdraw" and "Deposit").
 */
public final class ItemOptionEvent extends Event {

	/**
	 * The option, from 1 to 5.
	 */
	private final int option;

	/**
	 * The interface the item was shown on.
	 */
	private final int interfaceId;

	/**
	 * The item's id.
	 */
	private final int id;

	/**
	 * The item's slot.
	 */
	private final int slot;

	/**
	 * Creates the item option event.
	 * @param option The option, from 1 to 5.
	 * @param interfaceId The interface the item was shown on.
	 * @param id The item's id.
	 * @param slot The item's slot.
	 */
	public ItemOptionEvent(int option, int interfaceId, int id, int slot) {
		this.option = option;
		this.interfaceId = interfaceId;
		this.id = id;
		this.slot = slot;
	}

	/**
	 * Gets the option.
	 * @return The option, from 1 to 5.
	 */
	public int getOption() {
		return option;
	}

	/**
	 * Gets the interface the item was shown on.
	 * @return The interface's id.
	 */
	public int getInterfaceId() {
		return interfaceId;
	}

	/**
	 * Gets the item's id.
	 * @return The id.
	 */
	public int getId() {
		return id;
	}

	/**
	 * Gets the item's slot.
	 * @return The slot.
	 */
	public int getSlot() {
		return slot;
	}

}
