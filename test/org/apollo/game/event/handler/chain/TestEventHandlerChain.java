package org.apollo.game.event.handler.chain;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apollo.game.event.handler.EventHandler;
import org.apollo.game.event.handler.EventHandlerContext;
import org.apollo.game.event.impl.ButtonEvent;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests who hears of an event when a handler before them fails or breaks the
 * chain.
 */
public final class TestEventHandlerChain {

	/**
	 * The chain's logger, quiet for these tests.
	 */
	private final Logger logger = Logger.getLogger(EventHandlerChain.class.getName());

	/**
	 * The player.
	 */
	private final Player player = new Player(new PlayerCredentials("clicker", "pw", 0, 0), new Position(3222, 3222));

	/**
	 * Who has heard of the event, in order.
	 */
	private final List<String> heard = new ArrayList<>();

	/**
	 * Quietens the logger.
	 */
	@BeforeEach
	public void quieten() {
		logger.setLevel(Level.OFF);
	}

	/**
	 * Puts the logger back.
	 */
	@AfterEach
	public void restore() {
		logger.setLevel(null);
	}

	/**
	 * What a handler does besides hearing of the event.
	 */
	private interface Deed {

		/**
		 * Does it.
		 * @param ctx The chain's context.
		 * @throws Throwable if that is what it does.
		 */
		void run(EventHandlerContext ctx) throws Throwable;

	}

	/**
	 * Creates a handler.
	 * @param name Its name.
	 * @param deed What it does.
	 * @return The handler.
	 */
	private EventHandler<ButtonEvent> handler(String name, Deed deed) {
		return new EventHandler<>() {

			@Override
			public void handle(EventHandlerContext ctx, Player player, ButtonEvent event) {
				heard.add(name);
				try {
					deed.run(ctx);
				} catch (Throwable t) {
					TestEventHandlerChain.<RuntimeException>raise(t);
				}
			}

		};
	}

	/**
	 * Throws anything, as a script can.
	 * @param <T> What the compiler takes it for.
	 * @param t What to throw.
	 * @throws T always.
	 */
	@SuppressWarnings("unchecked")
	private static <T extends Throwable> void raise(Throwable t) throws T {
		throw (T) t;
	}

	/**
	 * Has a chain handle a click.
	 * @param chain The chain.
	 * @return Whether every handler did its part.
	 */
	private boolean click(EventHandlerChain<ButtonEvent> chain) {
		heard.clear();
		return chain.handle(player, new ButtonEvent(1));
	}

	/**
	 * Tests that whatever a plugin fails with, those after it hear of the
	 * event, and that the chain says one failed.
	 */
	@Test
	public void testFailingPlugin() {
		EventHandlerChain<ButtonEvent> chain = new EventHandlerChain<>(List.of(handler("server", ctx -> { })));
		Throwable[] failure = new Throwable[1];
		chain.addLast(handler("first", ctx -> { }));
		chain.addLast(handler("failing", ctx -> {
			if (failure[0] != null) {
				throw failure[0];
			}
		}));
		chain.addLast(handler("next", ctx -> { }));
		chain.addLast(handler("last", ctx -> { }));
		assertTrue(click(chain));
		for (Throwable t : new Throwable[] { new IllegalStateException(), new NoSuchMethodError(), new StackOverflowError(),
			new OutOfMemoryError(), new Exception("checked") }) {
			failure[0] = t;
			assertFalse(click(chain), t.toString());
			assertEquals(List.of("server", "first", "failing", "next", "last"), heard, t.toString());
		}
		failure[0] = null;
		assertTrue(click(chain), "it works again");
	}

	/**
	 * Tests several plugins failing at once, the last among them.
	 */
	@Test
	public void testFailingPlugins() {
		EventHandlerChain<ButtonEvent> chain = new EventHandlerChain<>(List.of());
		for (int i = 0; i < 5; i++) {
			int number = i;
			chain.addLast(handler("plugin " + i, ctx -> {
				if (number % 2 == 0) {
					throw new IllegalStateException();
				}
			}));
		}
		assertFalse(click(chain));
		assertEquals(5, heard.size());
	}

	/**
	 * Tests a plugin whose failure cannot even be described.
	 */
	@Test
	public void testFailingBeyondDescription() {
		logger.setLevel(null);
		logger.setUseParentHandlers(false);
		try {
			EventHandlerChain<ButtonEvent> chain = new EventHandlerChain<>(List.of());
			chain.addLast(new EventHandler<>() {

				@Override
				public void handle(EventHandlerContext ctx, Player player, ButtonEvent event) {
					throw new IllegalStateException();
				}

				@Override
				public String toString() {
					throw new NoSuchMethodError("description, for this test");
				}

			});
			chain.addLast(handler("next", ctx -> { }));
			assertFalse(click(chain));
			assertEquals(List.of("next"), heard);
		} finally {
			logger.setUseParentHandlers(true);
		}
	}

	/**
	 * Tests that a failure of the server's own handlers stops the event: they
	 * check it for all the rest, which must not get one that is unchecked.
	 */
	@Test
	public void testFailingCheck() {
		EventHandlerChain<ButtonEvent> chain = new EventHandlerChain<>(List.of(handler("check", ctx -> {
			throw new NoSuchMethodError();
		}), handler("server", ctx -> { })));
		chain.addLast(handler("plugin", ctx -> { }));
		assertThrows(NoSuchMethodError.class, () -> click(chain));
		assertEquals(List.of("check"), heard);
	}

	/**
	 * Tests breaking the chain, by the server or by a plugin: nobody after it
	 * hears of the event, even if it fails right afterwards. Breaking it is
	 * not failing, and the next event is not affected.
	 */
	@Test
	public void testBreaking() {
		boolean[] breaks = { true, false, false };
		EventHandlerChain<ButtonEvent> chain = new EventHandlerChain<>(List.of(handler("check", ctx -> {
			if (breaks[0]) {
				ctx.breakHandlerChain();
			}
		}), handler("server", ctx -> { })));
		chain.addLast(handler("plugin", ctx -> {
			if (breaks[1]) {
				ctx.breakHandlerChain();
			}
			if (breaks[2]) {
				throw new IllegalStateException();
			}
		}));
		chain.addLast(handler("last", ctx -> { }));

		assertTrue(click(chain));
		assertEquals(List.of("check"), heard);
		breaks[0] = false;
		breaks[1] = true;
		assertTrue(click(chain));
		assertEquals(List.of("check", "server", "plugin"), heard);
		breaks[2] = true;
		assertFalse(click(chain));
		assertEquals(List.of("check", "server", "plugin"), heard);
		breaks[1] = false;
		assertFalse(click(chain));
		assertEquals(List.of("check", "server", "plugin", "last"), heard);
	}

}
