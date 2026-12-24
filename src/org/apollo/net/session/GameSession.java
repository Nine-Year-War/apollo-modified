package org.apollo.net.session;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
import org.apollo.game.event.impl.ConfigEvent;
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
	 * Whether the client may show an item where the server does not have it,
	 * or a setting the server does not have: it moves an item that is dragged,
	 * and switches the setting of a button that is clicked, before it tells
	 * the server. That is so if the event was dropped, or handling it failed.
	 * Set on the channel's event loop or the game thread, and cleared on the
	 * game thread.
	 */
	private volatile boolean wrongItems, wrongSettings;

	/**
	 * Whether the client has closed a window and the event was dropped. Set on
	 * the channel's event loop and cleared on the game thread.
	 */
	private volatile boolean droppedClose;

	/**
	 * The settings the client has been sent, by their ids: the last value of
	 * each is what the server has. Only used by the thread the player is being
	 * served on.
	 */
	private final Map<Integer, ConfigEvent> settings = new TreeMap<>();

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
		if (message instanceof ClosedInterfaceEvent) {
			droppedClose = true;
		} else {
			markWrong((Event) message);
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

		if (event instanceof ConfigEvent setting) {
			settings.put(setting.getId(), setting);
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
	public void handlePendingEvents(EventHandlerChainGroup chainGroup) {
		Event event;
		for (int i = 0; i < GameConstants.EVENTS_PER_PULSE && (event = eventQueue.poll()) != null; i++) {
			if ((player.isDead() || player.isBusy()) && !allowedWhenHelpless(event)) {
				continue;
			}

			handle(chainGroup, event);
		}

		catchUp(chainGroup);
	}

	/**
	 * Handles an event.
	 * @param chainGroup The event chain group.
	 * @param event The event.
	 */
	@SuppressWarnings("unchecked")
	private void handle(EventHandlerChainGroup chainGroup, Event event) {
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
			return;
		}

		boolean handled = false;
		try {
			handled = chain.handle(player, event);
		} catch (Throwable t) {
			// even an Error: it must not end the tick for everyone else
			logger.log(Level.SEVERE, "Error handling event for " + player + ".", t);
		}
		if (!handled) {
			markWrong(event);
		}
	}

	/**
	 * Marks what the client may show wrongly, now that an event was dropped or
	 * handling it failed.
	 * @param event The event.
	 */
	private void markWrong(Event event) {
		if (event instanceof SwitchItemEvent) {
			wrongItems = true;
		} else if (event instanceof ButtonEvent) {
			wrongSettings = true;
		}
	}

	/**
	 * Makes up for events that were dropped or failed, where the client has
	 * already done its part: a window it has closed is closed, and it is sent
	 * its items and settings as they are. That is done once a pulse at most,
	 * however many events there were. Each is noted as done first, as another
	 * event may be dropped meanwhile.
	 * <p>
	 * Clicks still on their way do not matter: the client has switched their
	 * settings before it gets these, and whatever handles a button that
	 * switches a setting sends that setting again.
	 * @param chainGroup The event chain group.
	 */
	private void catchUp(EventHandlerChainGroup chainGroup) {
		if (droppedClose) {
			droppedClose = false;
			handle(chainGroup, new ClosedInterfaceEvent());
		}
		if (wrongItems) {
			wrongItems = false;
			player.getInventory().forceRefresh();
			if (player.getInterfaceSet().contains(BankConstants.BANK_WINDOW_ID)) {
				player.getBank().forceRefresh();
			}
		}
		if (wrongSettings) {
			wrongSettings = false;
			// only those it has been sent: others, such as the volume of the
			// music, are the client's own, and right as they are
			List.copyOf(settings.values()).forEach(this::dispatchEvent);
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
