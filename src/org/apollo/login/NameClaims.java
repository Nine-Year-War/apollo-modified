package org.apollo.login;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The names of the players who are playing, from before they enter the world
 * until the game they left with is saved. Nobody may log in with one: they
 * would come back with what they had before that, and whoever they gave it to
 * would have it too.
 */
final class NameClaims {

	/**
	 * The names, encoded.
	 */
	private final Set<Long> names = ConcurrentHashMap.newKeySet();

	/**
	 * How many have been released.
	 */
	private final AtomicLong releases = new AtomicLong();

	/**
	 * Checks if a name is claimed.
	 * @param name The name, encoded.
	 * @return {@code true} if so.
	 */
	boolean isClaimed(long name) {
		return names.contains(name);
	}

	/**
	 * Claims a name.
	 * @param name The name, encoded.
	 * @return {@code false} if it is claimed already.
	 */
	boolean claim(long name) {
		return names.add(name);
	}

	/**
	 * Releases a name.
	 * @param name The name, encoded.
	 */
	void release(long name) {
		releases.incrementAndGet(); // first: whoever claims it next must see this
		names.remove(name);
	}

	/**
	 * Gets how many names have been released, of anyone. If that is the same
	 * before a game was loaded and after its name was claimed, nobody has
	 * played it, or saved it, in between: what was loaded is up to date.
	 * @return The number.
	 */
	long getReleases() {
		return releases.get();
	}

}
