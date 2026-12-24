package org.apollo.game.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.apollo.SentEvents;
import org.apollo.game.event.impl.CloseInterfaceEvent;
import org.apollo.game.event.impl.OpenDialogueEvent;
import org.apollo.game.model.inter.InterfaceListener;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.Test;

/**
 * Tests the interfaces a player has open.
 */
public class TestInterfaceSet {

	/**
	 * Tests a dialogue: it takes the place of an open window, as it does in
	 * the client, and its listener hears of its closing, once.
	 */
	@Test
	public void testDialogue() {
		Player player = new Player(new PlayerCredentials("talker", "pw", 0, 0), new Position(3222, 3222));
		InterfaceSet interfaces = player.getInterfaceSet();
		List<String> closed = new ArrayList<>();
		interfaces.openWindow(() -> closed.add("window"), 1908);
		SentEvents.take(player);

		interfaces.openDialogue(() -> closed.add("dialogue"), 2469);
		assertEquals(List.of("window"), closed);
		assertFalse(interfaces.contains(1908));
		assertTrue(interfaces.contains(2469));
		var sent = SentEvents.take(player);
		assertEquals(1, sent.size());
		assertEquals(2469, assertInstanceOf(OpenDialogueEvent.class, sent.get(0)).getInterfaceId());

		interfaces.close();
		assertFalse(interfaces.isOpen());
		interfaces.interfaceClosed();
		assertEquals(List.of("window", "dialogue"), closed);
		assertInstanceOf(CloseInterfaceEvent.class, SentEvents.take(player).get(0));
	}

	/**
	 * Tests a window whose listener fails as it closes: it is closed all the
	 * same, on the client too, and another can be opened.
	 */
	@Test
	public void testFailingListener() {
		Player player = new Player(new PlayerCredentials("player", "password", 0, 0), new Position(3222, 3222));
		InterfaceSet interfaces = player.getInterfaceSet();
		InterfaceListener failing = () -> {
			throw new NoSuchMethodError("for this test");
		};
		interfaces.openWindow(failing, 1);
		SentEvents.take(player);
		interfaces.close();
		assertFalse(interfaces.isOpen());
		assertTrue(SentEvents.take(player).stream().anyMatch(CloseInterfaceEvent.class::isInstance));

		interfaces.openWindow(failing, 1);
		interfaces.openWindow(2);
		assertTrue(interfaces.contains(2));
	}

}
