package org.apollo.net.session;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.ServerContext;
import org.apollo.game.GameConstants;
import org.apollo.game.GameService;
import org.apollo.game.event.Event;
import org.apollo.game.event.handler.chain.EventHandlerChainGroup;
import org.apollo.game.event.handler.chain.EventHandlerChain;
import org.apollo.game.event.impl.ButtonEvent;
import org.apollo.game.event.impl.ChatEvent;
import org.apollo.game.event.impl.ClosedInterfaceEvent;
import org.apollo.game.event.impl.KeepAliveEvent;
import org.apollo.game.event.impl.LogoutEvent;
import org.apollo.game.event.impl.SwitchItemEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.inter.bank.BankConstants;
import org.apollo.net.codec.game.GameEventEncoder;
import org.apollo.net.codec.game.GamePacket;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;

/**
 * A game session.
 * @author Graham
 */
public final class GameSession extends Session {

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(GameSession.class.getName());

	/**
	 * The server context.
	 */
	private final ServerContext context;

	/**
	 * The queue of pending {@link Event}s.
	 */
	private final BlockingQueue<Event> eventQueue = new ArrayBlockingQueue<Event>(GameConstants.EVENTS_PER_PULSE);

	/**
	 * The player.
	 */
	private final Player player;

	/**
	 * Whether this session has had an event dropped, which is logged once.
	 * Only used on the channel's event loop.
	 */
	private boolean droppedEvents;

	/**
	 * Whether an item the player dragged has been dropped with the event, so
	 * that the client shows it where the server does not have it. Set on the
	 * channel's event loop and cleared on the game thread.
	 */
	private volatile boolean droppedDrag;

	/**
	 * Creates a login session for the specified channel.
	 * @param channel The channel.
	 * @param context The server context.
	 * @param player The player.
	 */
	public GameSession(Channel channel, ServerContext context, Player player) {
		super(channel);
		this.context = context;
		this.player = player;
	}

	@Override
	public void messageReceived(Object message) throws Exception {
		if (eventQueue.offer((Event) message)) {
			return;
		}
		if (message instanceof SwitchItemEvent) {
			droppedDrag = true;
		}
		if (!droppedEvents) {
			droppedEvents = true;
			logger.warning(player + " is sending more than " + GameConstants.EVENTS_PER_PULSE + " events a pulse, dropping some.");
		}
	}

	/**
	 * Encodes and dispatches the specified event.
	 * @param event The event.
	 */
	public void dispatchEvent(Event event) {
		Channel channel = getChannel();
		if (!channel.isActive()) {
			return;
		}

		// Encode on the calling (game) thread, as events may reference game
		// state that changes once this method returns. Only the finished packet
		// is handed to Netty, whose event loop applies the ISAAC cipher in
		// write order.
		GamePacket packet = GameEventEncoder.encode(context.getRelease(), event);
		if (packet == null) {
			logger.warning("No encoder for event: " + event.getClass().getName() + ".");
			return;
		}

		if (event.getClass() == LogoutEvent.class) {
			channel.writeAndFlush(packet).addListener(ChannelFutureListener.CLOSE);
		} else {
			channel.write(packet, channel.voidPromise());
		}
	}

	/**
	 * Flushes the events written since the last flush to the client. Called
	 * once per pulse, after the client has been synchronized.
	 */
	public void flush() {
		Channel channel = getChannel();
		if (channel.isActive()) {
			channel.flush();
		}
	}

	/**
	 * Checks if a player who cannot act may still do something. One with no
	 * hitpoints left may not walk, use items or give commands until they
	 * respawn: what they have on them is what their death costs them. Nor may
	 * one who is busy (teleporting: see {@link Player#isBusy()}). Buttons and
	 * dragged items are left to their handlers, as the client switches some
	 * buttons (prayers) and moves the items before it asks, and must be put
	 * right.
	 * @param event What they did.
	 * @return {@code true} if they may.
	 */
	private static boolean allowedWhenHelpless(Event event) {
		return event instanceof ButtonEvent || event instanceof ChatEvent || event instanceof ClosedInterfaceEvent
				|| event instanceof KeepAliveEvent || event instanceof SwitchItemEvent;
	}

	/**
	 * Handles pending events for this session: at most as many as the queue
	 * holds, however fast the client sends more.
	 * @param chainGroup The event chain group.
	 */
	@SuppressWarnings("unchecked")
	public void handlePendingEvents(EventHandlerChainGroup chainGroup) {
		Event event;
		for (int i = 0; i < GameConstants.EVENTS_PER_PULSE && (event = eventQueue.poll()) != null; i++) {
			if ((player.isDead() || player.isBusy()) && !allowedWhenHelpless(event)) {
				continue;
			}

			// this lookup code really sucks!
			// TODO improve it!
			Class<? extends Event> eventType = event.getClass();
			EventHandlerChain<Event> chain = (EventHandlerChain<Event>) chainGroup.getChain(eventType);

			while (chain == null && eventType != null) {
				eventType = (Class<? extends Event>) eventType.getSuperclass();
				if (eventType == Event.class) {
					eventType = null;
				} else {
					chain = (EventHandlerChain<Event>) chainGroup.getChain(eventType);
				}
			}

			if (chain == null) {
				logger.warning("No chain for event: " + event.getClass().getName() + ".");
			} else {
				try {
					chain.handle(player, event);
				} catch (Throwable t) {
					// even an Error: it must not end the tick for everyone else
					logger.log(Level.SEVERE, "Error handling event for " + player + ".", t);
				}
			}
		}

		refreshAfterDroppedDrag();
	}

	/**
	 * Shows the player their items as they are, if one they dragged was
	 * dropped. It costs one refresh a pulse at most, however many were.
	 */
	private void refreshAfterDroppedDrag() {
		if (droppedDrag) {
			droppedDrag = false; // first: another may be dropped meanwhile
			player.getInventory().forceRefresh();
			if (player.getInterfaceSet().contains(BankConstants.BANK_WINDOW_ID)) {
				player.getBank().forceRefresh();
			}
		}
	}

	/**
	 * Called when the connection has closed: the player leaves the world.
	 */
	@Override
	public void destroy() throws Exception {
		context.getService(GameService.class).unregisterPlayer(player);
	}

}
