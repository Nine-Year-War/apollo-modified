package org.apollo.login;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.io.player.PlayerSave;

/**
 * A class which writes a single save.
 * @author Graham
 */
public final class PlayerSaverWorker implements Runnable {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(PlayerSaverWorker.class.getName());

	/**
	 * How many times to try to write a save before giving up.
	 */
	static final int ATTEMPTS = 3;

	/**
	 * How long to wait before trying again, in milliseconds.
	 */
	private static final int RETRY_DELAY = 250;

	/**
	 * The player's name.
	 */
	private final String name;

	/**
	 * The save.
	 */
	private final PlayerSave save;

	/**
	 * What to do once the save has been written, or given up on.
	 */
	private final Runnable finished;

	/**
	 * Creates the player saver worker.
	 * @param name The player's name.
	 * @param save The save.
	 * @param finished What to do once the save has been written, or given up
	 * on.
	 */
	public PlayerSaverWorker(String name, PlayerSave save, Runnable finished) {
		this.name = name;
		this.save = save;
		this.finished = finished;
	}

	@Override
	public void run() {
		try {
			for (int attempt = 1; !write(attempt) && attempt < ATTEMPTS; attempt++) {
				Thread.sleep(RETRY_DELAY);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} finally {
			finished.run();
		}
	}

	/**
	 * Tries to write the save.
	 * @param attempt Which attempt this is, from 1.
	 * @return {@code true} if it was written.
	 */
	private boolean write(int attempt) {
		try {
			save.write();
			return true;
		} catch (Exception e) {
			logger.log(Level.SEVERE, "Unable to save " + name + "'s game (attempt " + attempt + " of " + ATTEMPTS + ").", e);
			return false;
		}
	}

}
