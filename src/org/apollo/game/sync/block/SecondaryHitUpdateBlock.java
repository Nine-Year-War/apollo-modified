package org.apollo.game.sync.block;

/**
 * The second hit splat shown on a character in a pulse.
 */
public final class SecondaryHitUpdateBlock extends HitBlock {

	/**
	 * Creates the hit block.
	 * @param damage The damage dealt.
	 * @param type The hit type.
	 * @param currentHealth The current hitpoints, after the hit.
	 * @param maximumHealth The maximum hitpoints.
	 */
	public SecondaryHitUpdateBlock(int damage, int type, int currentHealth, int maximumHealth) {
		super(damage, type, currentHealth, maximumHealth);
	}

}
