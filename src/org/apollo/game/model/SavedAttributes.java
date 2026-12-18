package org.apollo.game.model;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The names of the character attributes saved with a player, such as a
 * plugin's settings. Other attributes last only until the player logs out.
 * <p>
 * Plugins register names when they load. A saved attribute must hold an
 * integer, a boolean or a string; other values are not saved.
 */
public final class SavedAttributes {

	/**
	 * The registered names.
	 */
	private static final Set<String> NAMES = ConcurrentHashMap.newKeySet();

	/**
	 * Registers an attribute to be saved.
	 * @param name The attribute's name.
	 */
	public static void register(String name) {
		NAMES.add(name);
	}

	/**
	 * Gets the names of the attributes to save.
	 * @return The names, as an unmodifiable snapshot.
	 */
	public static Set<String> names() {
		return Set.copyOf(NAMES);
	}

	/**
	 * This class cannot be instantiated.
	 */
	private SavedAttributes() {

	}

}
