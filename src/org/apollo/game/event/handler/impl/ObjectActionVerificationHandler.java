package org.apollo.game.event.handler.impl;

import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.impl.ObjectActionEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.World;
import org.apollo.game.model.region.Region;

/**
 * An event handler which verifies object action events: the object must be
 * where the client says it is, on the player's plane. The handlers after it,
 * and the plugins, can rely on that. Without it a client could make a bank
 * booth or a rock of any tile.
 */
public final class ObjectActionVerificationHandler extends EventHandler<ObjectActionEvent> {

	@Override
	public void handle(EventHandlerContext ctx, Player player, ObjectActionEvent event) {
		Position clicked = event.getPosition();
		Position position = new Position(clicked.getX(), clicked.getY(), player.getPosition().getHeight());
		Region region = World.getWorld().getRegionRepository().get(position);
		if (region == null || region.getObject(event.getId(), position) == null) {
			ctx.breakHandlerChain();
		}
	}

}
