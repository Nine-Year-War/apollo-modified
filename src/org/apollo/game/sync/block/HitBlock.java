package org.apollo.game.sync.block;

/**
 * A hit splat {@link SynchronizationBlock}, which also refreshes the health
 * bar shown above the character. Clients can show two hits per character per
 * pulse: the first is sent as a {@link HitUpdateBlock}, a second as a
 * {@link SecondaryHitUpdateBlock}.
 */
public abstract class HitBlock extends SynchronizationBlock {

	/**
	 * The hit type of a hit which did no damage (a blue splat).
	 */
	public static final int TYPE_BLOCKED = 0;

	/**
	 * The hit type of a normal, damaging hit (a red splat).
	 */
	public static final int TYPE_NORMAL = 1;

	/**
	 * The hit type of poison damage (a green splat).
	 */
	public static final int TYPE_POISON = 2;

	/**
	 * The damage dealt.
	 */
	private final int damage;

	/**
	 * The hit type.
	 */
	private final int type;

	/**
	 * The character's current hitpoints, after the hit.
	 */
	private final int currentHealth;

	/**
	 * The character's maximum hitpoints.
	 */
	private final int maximumHealth;

	/**
	 * Creates the hit block.
	 * @param damage The damage dealt.
	 * @param type The hit type.
	 * @param currentHealth The current hitpoints, after the hit.
	 * @param maximumHealth The maximum hitpoints.
	 */
	protected HitBlock(int damage, int type, int currentHealth, int maximumHealth) {
		this.damage = damage;
		this.type = type;
		this.currentHealth = currentHealth;
		this.maximumHealth = maximumHealth;
	}

	/**
	 * Gets the damage dealt.
	 * @return The damage.
	 */
	public int getDamage() {
		return damage;
	}

	/**
	 * Gets the hit type.
	 * @return The hit type.
	 */
	public int getType() {
		return type;
	}

	/**
	 * Gets the character's current hitpoints, after the hit.
	 * @return The current hitpoints.
	 */
	public int getCurrentHealth() {
		return currentHealth;
	}

	/**
	 * Gets the character's maximum hitpoints.
	 * @return The maximum hitpoints.
	 */
	public int getMaximumHealth() {
		return maximumHealth;
	}

}
