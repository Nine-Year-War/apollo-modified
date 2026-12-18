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
	private final int option;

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
	 * @param option The option slot, from 1 to 5.
	 * @param text The option's text, or {@code null} to remove the option.
	 * @param primary Whether the option is listed above the other options.
	 * Clients always order an "Attack" option by combat level instead.
	 */
	public SetPlayerActionEvent(int option, String text, boolean primary) {
		if (option < 1 || option > 5) {
			throw new IllegalArgumentException("option must be between 1 and 5: " + option);
		}
		this.option = option;
		this.text = text;
		this.primary = primary;
	}

	/**
	 * Gets the option slot.
	 * @return The option slot, from 1 to 5.
	 */
	public int getOption() {
		return option;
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
