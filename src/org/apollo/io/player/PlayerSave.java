package org.apollo.io.player;

/**
 * A copy of a player's game, ready to be written: see
 * {@link PlayerSaver#capture}.
 */
@FunctionalInterface
public interface PlayerSave {

	/**
	 * Writes the save where the saver keeps them, replacing the player's last
	 * one. Either all of it is written or none: if this fails, or the server
	 * dies in the middle, the last save is still whole. May be called again
	 * after it fails.
	 * @throws Exception if it cannot be written.
	 */
	void write() throws Exception;

}
