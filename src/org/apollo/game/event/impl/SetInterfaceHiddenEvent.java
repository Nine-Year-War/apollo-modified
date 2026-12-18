package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to hide or show an interface layer, such as the
 * special attack bar on the combat tab.
 */
public final class SetInterfaceHiddenEvent extends Event {

	/**
	 * The layer's id.
	 */
	private final int interfaceId;

	/**
	 * Whether to hide it.
	 */
	private final boolean hidden;

	/**
	 * Creates the event.
	 * @param interfaceId The layer's id.
	 * @param hidden {@code true} to hide it, {@code false} to show it.
	 */
	public SetInterfaceHiddenEvent(int interfaceId, boolean hidden) {
		this.interfaceId = interfaceId;
		this.hidden = hidden;
	}

	/**
	 * Gets the layer's id.
	 * @return The id.
	 */
	public int getInterfaceId() {
		return interfaceId;
	}

	/**
	 * Checks whether the layer is hidden.
	 * @return {@code true} if hidden, {@code false} if shown.
	 */
	public boolean isHidden() {
		return hidden;
	}

}
