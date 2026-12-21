package org.apollo.game.model.inv;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.game.model.EquipmentConstants;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.sync.block.AppearanceBlock;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests that a player's appearance is sent again when the items worn change,
 * and not when only an amount does (an arrow fired, a dart thrown).
 */
public class TestAppearanceInventoryListener {

	/**
	 * The player.
	 */
	private Player player;

	/**
	 * Creates a player and clears the blocks its creation added.
	 */
	@BeforeEach
	public void createPlayer() {
		player = new Player(new PlayerCredentials("appearance", "pw", 0, 0), new Position(3222, 3222));
		player.getBlockSet().clear();
	}

	/**
	 * Gets whether the player has an appearance update this tick, and clears
	 * the blocks.
	 * @return {@code true} if it has.
	 */
	private boolean updated() {
		boolean updated = player.getBlockSet().contains(AppearanceBlock.class);
		player.getBlockSet().clear();
		return updated;
	}

	/**
	 * Tests wielding, changing amounts and removing items.
	 */
	@Test
	public void testAmounts() {
		player.getEquipment().set(EquipmentConstants.ARROWS, new Item(882, 100));
		assertTrue(updated(), "arrows wielded");
		player.getEquipment().set(EquipmentConstants.ARROWS, new Item(882, 99));
		assertFalse(updated(), "an arrow fired");
		player.getEquipment().set(EquipmentConstants.WEAPON, new Item(806, 2));
		assertTrue(updated(), "darts wielded");
		player.getEquipment().set(EquipmentConstants.WEAPON, new Item(806, 1));
		assertFalse(updated(), "a dart thrown");
		player.getEquipment().reset(EquipmentConstants.WEAPON);
		assertTrue(updated(), "the last dart thrown");
		player.getEquipment().set(EquipmentConstants.ARROWS, new Item(884, 99));
		assertTrue(updated(), "other arrows");
	}

}
