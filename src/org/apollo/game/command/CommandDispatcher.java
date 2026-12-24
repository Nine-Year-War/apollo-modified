package org.apollo.game.command;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.apollo.game.model.Player;

/**
 * A class which dispatches {@link Command}s to {@link CommandListener}s. A
 * name belongs to one listener, and is the same in capitals or not.
 * @author Graham
 */
public final class CommandDispatcher {

	/**
	 * The listeners, by their commands' names (see {@link #key(String)}).
	 */
	private final Map<String, CommandListener> listeners = new HashMap<>();

	/**
	 * Creates the command dispatcher and registers a listener for the credits
	 * command.
	 */
	public CommandDispatcher() {
		// not in a plugin so it is harder for people to remove!
		register("credits", new CreditsCommandListener());
	}

	/**
	 * Registers a listener with the dispatcher. A name that is taken stays
	 * with the listener that has it: were it to change hands, a command would
	 * stop working, or do something else for somebody else, and nobody would
	 * be told.
	 * @param command The command's name.
	 * @param listener The listener.
	 * @throws IllegalArgumentException if there is a command of that name.
	 */
	public void register(String command, CommandListener listener) {
		CommandListener taken = listeners.putIfAbsent(key(command), listener);
		if (taken != null) {
			throw new IllegalArgumentException("::" + key(command) + " is a command of " + taken + " already, so " + listener
					+ " cannot have it. Rename one of them, or remove its plugin.");
		}
	}

	/**
	 * Removes a listener, if the command is its own.
	 * @param command The command's name.
	 * @param listener The listener.
	 */
	public void unregister(String command, CommandListener listener) {
		listeners.remove(key(command), listener);
	}

	/**
	 * Dispatches a command to the appropriate listener.
	 * @param player The player.
	 * @param command The command.
	 */
	public void dispatch(Player player, Command command) {
		CommandListener listener = listeners.get(key(command.getName()));
		if (listener != null) {
			listener.execute(player, command);
		}
	}

	/**
	 * Gets what a command is known by here: its name in lower case, whatever
	 * language this computer is set to.
	 * @param command The command's name.
	 * @return The key.
	 */
	private static String key(String command) {
		return command.toLowerCase(Locale.ROOT);
	}

}
