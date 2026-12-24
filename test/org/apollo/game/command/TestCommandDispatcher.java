package org.apollo.game.command;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apollo.game.model.Player;
import org.junit.jupiter.api.Test;

/**
 * Tests which listener a command goes to.
 */
public class TestCommandDispatcher {

	/**
	 * The dispatcher.
	 */
	private final CommandDispatcher dispatcher = new CommandDispatcher();

	/**
	 * What has heard a command, in order.
	 */
	private final List<String> heard = new ArrayList<>();

	/**
	 * Makes a listener that notes that it heard a command.
	 * @param name Its name.
	 * @return The listener.
	 */
	private CommandListener listener(String name) {
		return new CommandListener() {

			@Override
			public void execute(Player player, Command command) {
				heard.add(name);
			}

			@Override
			public String toString() {
				return name;
			}

		};
	}

	/**
	 * Has somebody type a command.
	 * @param name The command's name.
	 */
	private void type(String name) {
		dispatcher.dispatch(null, new Command(name, new String[0]));
	}

	/**
	 * Tests that a name belongs to whoever registered it first, however it is
	 * written: the second is told whose it is, and changes nothing.
	 */
	@Test
	public void testTakenName() {
		dispatcher.register("bank", listener("the first"));
		for (String name : new String[] { "bank", "Bank", "BANK" }) {
			Exception refusal = assertThrows(IllegalArgumentException.class, () -> dispatcher.register(name, listener("the second")));
			assertTrue(refusal.getMessage().contains("::bank"), refusal.getMessage());
			assertTrue(refusal.getMessage().contains("the first"), refusal.getMessage());
		}
		type("bank");
		type("BANK");
		assertEquals(List.of("the first", "the first"), heard);
	}

	/**
	 * Tests that nobody can take {@code ::credits}, which the server itself
	 * has.
	 */
	@Test
	public void testCredits() {
		assertThrows(IllegalArgumentException.class, () -> dispatcher.register("credits", listener("a plugin")));
	}

	/**
	 * Tests that a name can be used again once its listener has gone, and that
	 * only the listener that has it can give it up.
	 */
	@Test
	public void testUnregister() {
		CommandListener first = listener("the first"), second = listener("the second");
		dispatcher.register("Bank", first);
		dispatcher.unregister("bank", second);
		type("bank");
		dispatcher.unregister("BANK", first);
		type("bank");
		dispatcher.register("bank", second);
		type("bank");
		assertEquals(List.of("the first", "the second"), heard);
	}

	/**
	 * Tests that names are the same on every computer: in Turkish, a capital I
	 * is not the capital of i, and ::PING would not be ::ping.
	 */
	@Test
	public void testAnyLanguage() {
		Locale usual = Locale.getDefault();
		Locale.setDefault(Locale.of("tr", "TR"));
		try {
			dispatcher.register("ping", listener("ping"));
			type("PING");
			assertEquals(List.of("ping"), heard);
			assertThrows(IllegalArgumentException.class, () -> dispatcher.register("PING", listener("another")));
		} finally {
			Locale.setDefault(usual);
		}
	}

}
