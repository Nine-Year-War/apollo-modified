package org.apollo.game.event.handler.impl;

import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.impl.ItemOptionEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.World;
import org.apollo.game.model.def.ItemDefinition;
import org.apollo.game.model.inv.SynchronizationInventoryListener;

/**
 * Drops an item from the inventory: its fifth option, "Drop" unless the item
 * names another (which is left to the handlers after this one). The item
 * lands where the player stands (see
 * {@link org.apollo.game.model.region.GroundItems#dropFromInventory}).
 */
public final class DropItemEventHandler extends EventHandler<ItemOptionEvent> {

	/**
	 * The option that drops an item.
	 */
	public static final int DROP_OPTION = 5;

	@Override
	public void handle(EventHandlerContext ctx, Player player, ItemOptionEvent event) {
		if (event.getOption() != DROP_OPTION || event.getInterfaceId() != SynchronizationInventoryListener.INVENTORY_ID) {
			return;
		}
		int id = event.getId();
		ItemDefinition definition = id >= 0 && id < ItemDefinition.count() ? ItemDefinition.forId(id) : null;
		if (definition == null) {
			ctx.breakHandlerChain();
			return;
		}
		String option = definition.getInventoryAction(DROP_OPTION - 1);
		if (option != null && !option.equalsIgnoreCase("Drop")) {
			return; // the item's own fifth option, for a plugin
		}
		World.getWorld().getGroundItems().dropFromInventory(player, event.getSlot(), id);
		ctx.breakHandlerChain();
	}

}
