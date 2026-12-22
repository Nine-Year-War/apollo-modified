package org.apollo.game.event.impl;

import org.apollo.game.event.Event;

/**
 * An event sent to the client to bring one of its sidebar tabs to the front
 * (the magic tab, once a spell has been cast on an item).
 */
public final class SelectTabEvent extends Event {

	/**
	 * The tab's id, 0 to 13.
	 */
	private final int tab;

	/**
	 * Creates the select tab event.
	 * @param tab The tab's id, 0 to 13.
	 */
	public SelectTabEvent(int tab) {
		this.tab = tab;
	}

	/**
	 * Gets the tab's id.
	 * @return The id.
	 */
	public int getTab() {
		return tab;
	}

}
