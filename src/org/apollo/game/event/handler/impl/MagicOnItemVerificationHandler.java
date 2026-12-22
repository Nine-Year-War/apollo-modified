package org.apollo.game.event.handler.impl;

import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.impl.MagicOnItemEvent;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Item;
import org.apollo.game.model.Player;
import org.apollo.game.model.inv.SynchronizationInventoryListener;

/**
 * An event handler which verifies magic on item events: the item must be in
 * the slot of the player's inventory the client says it is. The plugins which
 * cast the spells can rely on that.
 */
public final class MagicOnItemVerificationHandler extends EventHandler<MagicOnItemEvent> {

	@Override
	public void handle(EventHandlerContext ctx, Player player, MagicOnItemEvent event) {
		Inventory inventory = player.getInventory();
		int slot = event.getSlot();
		if (event.getInterfaceId() != SynchronizationInventoryListener.INVENTORY_ID || slot >= inventory.capacity()) {
			ctx.breakHandlerChain();
			return;
		}
		Item item = inventory.get(slot);
		if (item == null || item.getId() != event.getId()) {
			ctx.breakHandlerChain();
		}
	}

}
