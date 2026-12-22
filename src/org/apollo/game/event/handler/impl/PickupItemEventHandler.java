package org.apollo.game.event.handler.impl;

import org.apollo.game.action.PickupItemAction;
import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.impl.PickupItemEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;

/**
 * Takes an item from the ground: if the player can see one there, they take
 * it once they reach it ({@link PickupItemAction}).
 */
public final class PickupItemEventHandler extends EventHandler<PickupItemEvent> {

	@Override
	public void handle(EventHandlerContext ctx, Player player, PickupItemEvent event) {
		Position position = new Position(event.getX(), event.getY(), player.getPosition().getHeight());
		if (World.getWorld().getGroundItems().find(player, event.getId(), position) == null) {
			ctx.breakHandlerChain();
			return;
		}
		player.startAction(new PickupItemAction(player, event.getId(), position));
	}

}
