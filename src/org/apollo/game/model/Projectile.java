package org.apollo.game.model;

import java.util.Objects;

/**
 * A projectile: a graphic flying from one tile to another, such as an arrow
 * or a spell. The client draws it; the server decides when what it carries
 * lands (see the combat plugin).
 * <p>
 * Times are in client cycles of 20 ms, counted from when the client receives
 * it, so 30 cycles are one game tick. Heights are in the client's units of 4
 * (about 1/32 of a tile): 0 is the ground.
 * @param source The tile it starts from.
 * @param destination The tile it flies to.
 * @param target The character it follows as it moves, or null to fly to the
 *     destination tile.
 * @param graphic The graphic (spot animation) id.
 * @param startHeight The height it starts at.
 * @param endHeight The height it ends at.
 * @param delay The cycle it appears on.
 * @param arrival The cycle it lands on.
 * @param pitch The angle it is fired at, in 1/256ths of a full turn.
 * @param offset How far from the source's centre it appears, in 1/128ths of a
 *     tile (64 is the source's edge).
 */
public record Projectile(Position source, Position destination, Character target, int graphic, int startHeight,
		int endHeight, int delay, int arrival, int pitch, int offset) {

	/**
	 * Creates a projectile.
	 * @throws NullPointerException if the source or destination is null.
	 * @throws IllegalArgumentException if it lands before it appears.
	 */
	public Projectile {
		Objects.requireNonNull(source, "source");
		Objects.requireNonNull(destination, "destination");
		if (delay < 0 || arrival < delay) {
			throw new IllegalArgumentException("delay " + delay + ", arrival " + arrival);
		}
	}

}
