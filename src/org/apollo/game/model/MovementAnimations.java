package org.apollo.game.model;

/**
 * The animations a player stands, turns, walks and runs with. They are part
 * of the appearance update, so every client sees them; plugins set them from
 * the weapon a player wields (a whip or a 2h sword is held differently).
 */
public record MovementAnimations(int stand, int standTurn, int walk, int turn180, int turn90Clockwise,
		int turn90CounterClockwise, int run) {

	/**
	 * The animations of a player with nothing special in their hands.
	 */
	public static final MovementAnimations DEFAULT = new MovementAnimations(808, 823, 819, 820, 821, 822, 824);

	/**
	 * Creates movement animations which keep the default turning animations.
	 * @param stand The standing animation.
	 * @param walk The walking animation.
	 * @param run The running animation.
	 * @return The movement animations.
	 */
	public static MovementAnimations of(int stand, int walk, int run) {
		return new MovementAnimations(stand, DEFAULT.standTurn, walk, DEFAULT.turn180, DEFAULT.turn90Clockwise,
				DEFAULT.turn90CounterClockwise, run);
	}

}
