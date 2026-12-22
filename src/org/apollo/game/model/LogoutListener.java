package org.apollo.game.model;

/**
 * Asked whether a player may log out: combat, for one, keeps a player in the
 * world until some time after a fight. Listeners are called on the game
 * thread.
 */
@FunctionalInterface
public interface LogoutListener {

	/**
	 * Called when a player wants to log out, and each tick after their
	 * connection has closed until they may.
	 * @param player The player.
	 * @return {@code false} to keep them in the world.
	 */
	boolean mayLogOut(Player player);

}
