package org.apollo;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.GameConstants;
import org.apollo.game.event.Event;
import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.handler.chain.EventHandlerChain;
import org.apollo.game.event.handler.chain.EventHandlerChainGroup;
import org.apollo.game.event.impl.ButtonEvent;
import org.apollo.game.event.impl.ConfigEvent;
import org.apollo.game.event.impl.KeepAliveEvent;
import org.apollo.game.event.impl.SwitchItemEvent;
import org.apollo.game.model.Inventory;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.inv.InventoryAdapter;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.release.r317.Release317;
import org.apollo.net.session.GameSession;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * Tests what a session sends its client again when an event is dropped, or
 * when the server's own handling of it fails. {@link TestServer} does so with
 * the plugins.
 */
public final class TestGameSession {

	/**
	 * The loggers of what is made to go wrong, quiet for these tests.
	 */
	private final List<Logger> loggers = List.of(Logger.getLogger(GameSession.class.getName()));

	/**
	 * The client's side of the connection.
	 */
	private final EmbeddedChannel channel = new EmbeddedChannel();

	/**
	 * The player.
	 */
	private final Player player = new Player(new PlayerCredentials("clicker", "pw", 0, 0), new Position(3222, 3222));

	/**
	 * The session.
	 */
	private final GameSession session = new GameSession(channel,
			new ServerContext(new Release317(), new ServerConfig(317, 377, 1, 2, 3, 0, null), new ServiceManager(new Service[0])), player);

	/**
	 * Whether the server's own handlers fail.
	 */
	private boolean failing;

	/**
	 * How often the player has been sent all their items.
	 */
	private int refreshes;

	/**
	 * The handlers.
	 */
	private final EventHandlerChainGroup chains = new EventHandlerChainGroup(Map.of(ButtonEvent.class, chain(), SwitchItemEvent.class, chain(),
			KeepAliveEvent.class, chain()));

	/**
	 * Creates a chain with one handler, the server's own.
	 * @param <E> The type of event.
	 * @return The chain.
	 */
	private <E extends Event> EventHandlerChain<E> chain() {
		return new EventHandlerChain<>(List.of(new EventHandler<E>() {

			@Override
			public void handle(EventHandlerContext ctx, Player player, E event) {
				if (failing) {
					throw new NoSuchMethodError("handling, for this test");
				}
			}

		}));
	}

	/**
	 * Quietens the loggers, and counts the times the items are sent.
	 */
	@BeforeEach
	public void start() {
		loggers.forEach(logger -> logger.setLevel(Level.OFF));
		player.getInventory().addListener(new InventoryAdapter() {

			@Override
			public void itemsUpdated(Inventory inventory) {
				refreshes++;
			}

		});
	}

	/**
	 * Puts the loggers back, and closes the connection.
	 */
	@AfterEach
	public void stop() {
		loggers.forEach(logger -> logger.setLevel(null));
		channel.finishAndReleaseAll();
	}

	/**
	 * Handles what has been received, and gets the settings that are sent.
	 * @return Each one's id and value.
	 */
	private List<List<Integer>> pulse() {
		session.handlePendingEvents(chains);
		return sent();
	}

	/**
	 * Gets the settings sent since the last time.
	 * @return Each one's id and value.
	 */
	private List<List<Integer>> sent() {
		channel.flush();
		List<List<Integer>> settings = new ArrayList<>();
		GamePacket packet;
		while ((packet = channel.readOutbound()) != null) {
			settings.add(List.of(packet.getPayload().readUnsignedShortLE(),
					packet.getOpcode() == 36 ? packet.getPayload().readByte() : packet.getPayload().readableBytes()));
			packet.getPayload().release();
		}
		return settings;
	}

	/**
	 * Receives an event after as many as one pulse takes.
	 * @param event The event, which is dropped.
	 * @throws Exception if it cannot be.
	 */
	private void drop(Event event) throws Exception {
		for (int i = 0; i < GameConstants.EVENTS_PER_PULSE; i++) {
			session.messageReceived(new KeepAliveEvent());
		}
		session.messageReceived(event);
	}

	/**
	 * Tests a button: after its click was dropped, or the server failed to
	 * handle it, every setting is sent once more, with its last value.
	 * @throws Exception if an event cannot be received.
	 */
	@Test
	public void testSettings() throws Exception {
		drop(new ButtonEvent(1));
		assertEquals(List.of(), pulse(), "no settings yet");

		session.dispatchEvent(new ConfigEvent(83, 1));
		session.dispatchEvent(new ConfigEvent(43, 2));
		session.dispatchEvent(new ConfigEvent(83, 0));
		assertEquals(3, sent().size());
		session.messageReceived(new ButtonEvent(1));
		assertEquals(List.of(), pulse(), "handled");
		drop(new KeepAliveEvent());
		assertEquals(List.of(), pulse(), "nothing the client switches");

		List<List<Integer>> settings = List.of(List.of(43, 2), List.of(83, 0));
		drop(new ButtonEvent(1));
		assertEquals(settings, pulse(), "dropped");
		assertEquals(List.of(), pulse(), "once");
		failing = true;
		session.messageReceived(new ButtonEvent(1));
		assertEquals(settings, pulse(), "failed");
		assertEquals(List.of(), pulse(), "once");
		assertEquals(0, refreshes, "and no items");
	}

	/**
	 * Tests a click that is dropped whilst the settings are being sent for one
	 * before it: they are sent again on the next pulse.
	 * @throws Exception if an event cannot be received.
	 */
	@Test
	public void testDroppedMeanwhile() throws Exception {
		session.dispatchEvent(new ConfigEvent(83, 1));
		sent();
		drop(new ButtonEvent(1));
		boolean[] busy = { true };
		channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {

			@Override
			public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
				if (busy[0]) {
					busy[0] = false;
					drop(new ButtonEvent(1));
				}
				super.write(ctx, message, promise);
			}

		});
		assertEquals(List.of(List.of(83, 1)), pulse());
		assertFalse(busy[0]);
		assertEquals(List.of(List.of(83, 1)), pulse(), "for the second");
		assertEquals(List.of(), pulse());
	}

	/**
	 * Tests a dragged item in the same way: every item is sent once more.
	 * @throws Exception if an event cannot be received.
	 */
	@Test
	public void testItems() throws Exception {
		session.dispatchEvent(new ConfigEvent(83, 1));
		sent();
		SwitchItemEvent drag = new SwitchItemEvent(3214, false, 0, 1);
		session.messageReceived(drag);
		pulse();
		assertEquals(0, refreshes, "handled");
		drop(drag);
		assertEquals(List.of(), pulse(), "no settings");
		assertEquals(1, refreshes, "dropped");
		pulse();
		assertEquals(1, refreshes, "once");
		failing = true;
		session.messageReceived(drag);
		pulse();
		assertEquals(2, refreshes, "failed");
		pulse();
		assertEquals(2, refreshes, "once");
	}

}
