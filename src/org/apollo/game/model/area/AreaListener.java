package org.apollo.game.model.area;

import java.util.List;

import org.apollo.game.model.Player;

/**
 * Notified when a player goes into or out of areas: on foot, by teleporting,
 * by logging in or out, or because the areas themselves changed. Listeners
 * are called on the game thread, once the tick's movement is over.
 */
@FunctionalInterface
public interface AreaListener {

	/**
	 * Called when the areas a player is in have changed.
	 * @param player The player. {@link Player#getAreas()} is where they are now.
	 * @param left The areas they have left.
	 * @param entered The areas they have entered.
	 */
	void areasChanged(Player player, List<Area> left, List<Area> entered);

}
