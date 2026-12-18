package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to show an item's model in an interface
 * component, such as the weapon on the combat tab.
 */
public final class SetInterfaceItemModelEvent extends Event {

	/**
	 * The item id that clears the component.
	 */
	public static final int NO_ITEM = 65535;

	/**
	 * The component's id.
	 */
	private final int interfaceId;

	/**
	 * The item's id, or {@link #NO_ITEM}.
	 */
	private final int itemId;

	/**
	 * The zoom, as a percentage of the item's own icon zoom: higher is smaller.
	 */
	private final int zoom;

	/**
	 * Creates the event.
	 * @param interfaceId The component's id.
	 * @param itemId The item's id, or {@link #NO_ITEM} to clear the component.
	 * @param zoom The zoom, as a percentage of the item's icon zoom: higher is smaller.
	 */
	public SetInterfaceItemModelEvent(int interfaceId, int itemId, int zoom) {
		this.interfaceId = interfaceId;
		this.itemId = itemId;
		this.zoom = zoom;
	}

	/**
	 * Gets the component's id.
	 * @return The id.
	 */
	public int getInterfaceId() {
		return interfaceId;
	}

	/**
	 * Gets the item's id.
	 * @return The id, or {@link #NO_ITEM}.
	 */
	public int getItemId() {
		return itemId;
	}

	/**
	 * Gets the zoom.
	 * @return The zoom.
	 */
	public int getZoom() {
		return zoom;
	}

}
