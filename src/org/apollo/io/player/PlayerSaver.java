package org.apollo.io.player;

import org.apollo.game.model.Player;

/**
 * An interface which may be implemented by others which are capable of saving
 * players. For example, implementations might include text-based, binary and
 * SQL savers.
 * <p>
 * Saving is in two steps, because it takes two threads. The player is copied
 * on the game thread, which is the only one that changes players, so a save
 * is always one moment of a player's game; the copy is written later on
 * another thread, so that a slow disk does not hold up the game.
 * @author Graham
 */
public interface PlayerSaver {

	/**
	 * Copies everything of a player that is to be saved, as it is now. Called
	 * on the game thread: it must be quick, and what it returns must not
	 * refer to the player.
	 * @param player The player to save.
	 * @return The copy, to be written.
	 * @throws Exception if an error occurs.
	 */
	PlayerSave capture(Player player) throws Exception;

}
