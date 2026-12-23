package org.apollo.game;

import org.apollo.game.model.Position;

/**
 * Contains game-related constants.
 * @author Graham
 */
public final class GameConstants {

	/**
	 * The delay between consecutive pulses, in milliseconds.
	 */
	public static final int PULSE_DELAY = 600;

	/**
	 * The maximum events per pulse per session.
	 */
	public static final int EVENTS_PER_PULSE = 10;

	/**
	 * Home: Edgeville, in the open just west of the bank. New players start
	 * here, the dead come back here, and {@code ::home} leads here.
	 */
	public static final Position HOME = new Position(3087, 3496);

	/**
	 * Default private constructor to prevent instantiation by other classes.
	 */
	private GameConstants() {

	}

}
