package org.apollo.game.model.inv;

import java.util.Arrays;

import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.sync.block.SynchronizationBlock;

/**
 * An {@link InventoryListener} which updates the player's appearance when
 * the items worn change.
 * <p>
 * Appearance shows which item is in each slot, not how many: a change that
 * leaves the same item in a slot (an arrow fired, a dart thrown) shows
 * nothing new, so it sends nothing. Otherwise every shot would send the
 * player's whole appearance to everyone around.
 * @author Graham
 */
public final class AppearanceInventoryListener extends InventoryAdapter {

	/**
	 * The id of the item in each slot when the appearance was last updated,
	 * or -1 for none.
	 */
	private int[] shown = new int[0];

	/**
	 * The player.
	 */
	private final Player player;

	/**
	 * Creates the appearance inventory listener.
	 * @param player The player.
	 */
	public AppearanceInventoryListener(Player player) {
		this.player = player;
	}

	/**
	 * Updates the player's appearance.
	 */
	private void update() {
		player.getBlockSet().add(SynchronizationBlock.createAppearanceBlock(player));
	}

	@Override
	public void itemUpdated(Inventory inventory, int slot, Item item) {
		if (shown.length != inventory.capacity()) {
			remember(inventory);
		} else {
			int id = item == null ? -1 : item.getId();
			if (shown[slot] == id) {
				return;
			}
			shown[slot] = id;
		}
		update();
	}

	@Override
	public void itemsUpdated(Inventory inventory) {
		remember(inventory);
		update();
	}

	/**
	 * Remembers the item in every slot.
	 * @param inventory The inventory.
	 */
	private void remember(Inventory inventory) {
		if (shown.length != inventory.capacity()) {
			shown = new int[inventory.capacity()];
		}
		Arrays.fill(shown, -1);
		for (int slot = 0; slot < shown.length; slot++) {
			Item item = inventory.get(slot);
			if (item != null) {
				shown[slot] = item.getId();
			}
		}
	}

}
