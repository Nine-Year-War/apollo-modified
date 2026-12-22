package org.apollo.game.sync.block;

import org.apollo.game.model.Appearance;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.MovementAnimations;

/**
 * The appearance {@link SynchronizationBlock}.
 * @author Graham
 */
public final class AppearanceBlock extends SynchronizationBlock {

	/**
	 * The player's name.
	 */
	private final long name;

	/**
	 * The player's appearance.
	 */
	private final Appearance appearance;

	/**
	 * The player's combat level.
	 */
	private final int combat;

	/**
	 * The player's total skill level (or 0).
	 */
	private final int skill;

	/**
	 * The player's equipment.
	 */
	private final Inventory equipment;

	/**
	 * The player's movement animations.
	 */
	private final MovementAnimations movementAnimations;

	/**
	 * The player's prayer icon (see {@link org.apollo.game.model.Player#getPrayerIcon()}).
	 */
	private final int prayerIcon;

	/**
	 * Whether the player has a skull over their head.
	 */
	private final boolean skulled;

	/**
	 * Creates the appearance block.
	 * @param name The player's name.
	 * @param appearance The appearance.
	 * @param combat The player's combat.
	 * @param skill The player's skill, or 0 if showing the combat level.
	 * @param equipment The player's equipment.
	 * @param movementAnimations The player's movement animations.
	 * @param prayerIcon The player's prayer icon.
	 * @param skulled Whether the player has a skull over their head.
	 */
	AppearanceBlock(long name, Appearance appearance, int combat, int skill, Inventory equipment,
			MovementAnimations movementAnimations, int prayerIcon, boolean skulled) {
		this.name = name;
		this.appearance = appearance;
		this.combat = combat;
		this.skill = skill;
		this.equipment = equipment.clone();
		this.movementAnimations = movementAnimations;
		this.prayerIcon = prayerIcon;
		this.skulled = skulled;
	}

	/**
	 * Gets the player's name.
	 * @return The player's name.
	 */
	public long getName() {
		return name;
	}

	/**
	 * Gets the player's appearance.
	 * @return The player's appearance.
	 */
	public Appearance getAppearance() {
		return appearance;
	}

	/**
	 * Gets the player's combat level.
	 * @return The player's combat level.
	 */
	public int getCombatLevel() {
		return combat;
	}

	/**
	 * Gets the player's skill level.
	 * @return The player's skill level.
	 */
	public int getSkillLevel() {
		return skill;
	}

	/**
	 * Gets the player's equipment.
	 * @return The player's equipment.
	 */
	public Inventory getEquipment() {
		return equipment;
	}

	/**
	 * Gets the player's movement animations.
	 * @return The movement animations.
	 */
	public MovementAnimations getMovementAnimations() {
		return movementAnimations;
	}

	/**
	 * Gets the player's prayer icon.
	 * @return The icon (see {@link org.apollo.game.model.Player#getPrayerIcon()}).
	 */
	public int getPrayerIcon() {
		return prayerIcon;
	}

	/**
	 * Checks if the player has a skull over their head.
	 * @return {@code true} if so.
	 */
	public boolean isSkulled() {
		return skulled;
	}

}
