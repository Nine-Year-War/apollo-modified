package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An {@link Event} which sets one of the right-click options the client shows
 * on other players. Selecting it sends a {@link PlayerActionEvent}.
 */
public final class SetPlayerActionEvent extends Event {

	/**
	 * The option slot, from 1 to 5.
	 */
	private final int slot;

	/**
	 * The option's text, or {@code null} to remove the option.
	 */
	private final String text;

	/**
	 * Whether the option is listed above the other options.
	 */
	private final boolean primary;

	/**
	 * Creates the event.
	 * @param slot The option slot, from 1 to 5.
	 * @param text The option's text, or {@code null} to remove the option.
	 * @param primary Whether the option is listed above the other options.
	 * Clients always order an "Attack" option by combat level instead.
	 */
	public SetPlayerActionEvent(int slot, String text, boolean primary) {
		if (slot < 1 || slot > 5) {
			throw new IllegalArgumentException("slot must be between 1 and 5: " + slot);
		}
		this.slot = slot;
		this.text = text;
		this.primary = primary;
	}

	/**
	 * Gets the option slot.
	 * @return The option slot, from 1 to 5.
	 */
	public int getSlot() {
		return slot;
	}

	/**
	 * Gets the option's text.
	 * @return The text, or {@code null} if the option is removed.
	 */
	public String getText() {
		return text;
	}

	/**
	 * Checks if the option is listed above the other options.
	 * @return {@code true} if so.
	 */
	public boolean isPrimary() {
		return primary;
	}

}
