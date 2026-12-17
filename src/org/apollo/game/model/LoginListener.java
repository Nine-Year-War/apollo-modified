package org.apollo.game.model;

/**
 * Notified when a player has logged in. Listeners are called on the game
 * thread, at the start of the first pulse after the player was registered.
 */
@FunctionalInterface
public interface LoginListener {

	/**
	 * Called when a player has logged in.
	 * @param player The player.
	 */
	void playerLoggedIn(Player player);

}
