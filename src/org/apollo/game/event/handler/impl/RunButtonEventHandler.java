package org.apollo.game.event.handler.impl;

import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.impl.ButtonEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.RunEnergy;

/**
 * Handles the walk and run buttons on the player controls tab (interface
 * 147). The client switches its own button when it is clicked; if the server
 * refuses (no energy, or running is disabled), {@link RunEnergy} sets it back.
 */
public final class RunButtonEventHandler extends EventHandler<ButtonEvent> {

	/**
	 * The walk button.
	 */
	public static final int WALK_BUTTON = 152;

	/**
	 * The run button.
	 */
	public static final int RUN_BUTTON = 153;

	@Override
	public void handle(EventHandlerContext ctx, Player player, ButtonEvent event) {
		int id = event.getInterfaceId();
		if (id == WALK_BUTTON) {
			player.getRunEnergy().setEnabled(false);
			ctx.breakHandlerChain();
		} else if (id == RUN_BUTTON) {
			player.getRunEnergy().setEnabled(true);
			ctx.breakHandlerChain();
		}
	}

}
