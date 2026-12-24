package org.apollo.game.event.handler.impl;

import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.impl.SwitchItemEvent;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Player;
import org.apollo.game.model.inter.bank.BankConstants;
import org.apollo.game.model.inv.SynchronizationInventoryListener;

/**
 * An {@link EventHandler} which updates an {@link Inventory} when the client
 * sends a {@link SwitchItemEvent} to the server: an item dragged to another
 * slot of the inventory, or of the bank while it is open. The equipment's
 * slots cannot be dragged between in the client, so an event for them is
 * forged (it would wear a sword as a cape, and another sword besides) and is
 * ignored.
 * <p>
 * The client moves the item before it asks. A player who cannot act (one who
 * is dying or teleporting) is not allowed to, so the client is sent the items
 * as they are: it would show them in the wrong slots otherwise, and clicks on
 * them would do nothing.
 * @author Graham
 */
public final class SwitchItemEventHandler extends EventHandler<SwitchItemEvent> {

	@Override
	public void handle(EventHandlerContext ctx, Player player, SwitchItemEvent event) {
		Inventory inventory;
		boolean insertPermitted = false;

		// TODO is there a better way of doing this??
		switch (event.getInterfaceId()) {
		case SynchronizationInventoryListener.INVENTORY_ID:
		case BankConstants.SIDEBAR_INVENTORY_ID:
		case BankConstants.DEPOSIT_BOX_INVENTORY_ID:
			inventory = player.getInventory();
			break;
		case BankConstants.BANK_INVENTORY_ID:
			if (!player.getInterfaceSet().contains(BankConstants.BANK_WINDOW_ID)) {
				return;
			}
			inventory = player.getBank();
			insertPermitted = true;
			break;
		default:
			return; // not a known inventory, ignore
		}

		if (player.isDead() || player.isBusy()) {
			inventory.forceRefresh();
			ctx.breakHandlerChain();
			return;
		}

		if (event.getOldSlot() >= 0 && event.getNewSlot() >= 0 && event.getOldSlot() < inventory.capacity() && event.getNewSlot() < inventory.capacity()) {
			// events must be fired for it to work if a sidebar inv overlay is used
			inventory.swap(insertPermitted ? event.isInserting() : false, event.getOldSlot(), event.getNewSlot());
		}
	}

}
