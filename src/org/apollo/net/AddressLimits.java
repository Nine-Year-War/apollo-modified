package org.apollo.net;

import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.logging.Logger;

/**
 * Holds every address to its share of what all of them need: threads and
 * memory. Without this, one computer could make connections until there is
 * nothing left for anyone else's, or guess at passwords all day. What an
 * address does in a minute counts until the minute is over, whenever in it
 * that was.
 * <p>
 * This is used by the thread that accepts connections, those that serve them
 * and those that load players.
 */
public final class AddressLimits {

	/**
	 * How many connections an address may make in a minute, for each it may
	 * have at once. A client makes eleven as it starts, one after another,
	 * most of them for a single file.
	 */
	static final int CONNECTIONS_PER_MINUTE = 4;

	/**
	 * How many wrong passwords an address may try in a minute, not counting
	 * those still being checked when it reaches this.
	 */
	public static final int FAILED_LOGINS = 10;

	/**
	 * How much of an IPv6 address counts, in bytes. Whoever is given one is
	 * given all that start with the same half: they could use a new one for
	 * every connection.
	 */
	private static final int SIGNIFICANT_BYTES = 8;

	/**
	 * The logger for this class.
	 */
	private static final Logger logger = Logger.getLogger(AddressLimits.class.getName());

	/**
	 * How many connections an address may have at once, or 0 if there are no
	 * limits at all.
	 */
	private final int maximum;

	/**
	 * Gets the time, in nanoseconds since anything.
	 */
	private final LongSupplier clock;

	/**
	 * How many connections each address has.
	 */
	private final Map<ByteBuffer, Integer> open = new HashMap<>();

	/**
	 * How many each has made this minute.
	 */
	private final Map<ByteBuffer, Integer> opened = new HashMap<>();

	/**
	 * How many wrong passwords each has tried this minute.
	 */
	private final Map<ByteBuffer, Integer> failedLogins = new HashMap<>();

	/**
	 * The addresses that have been refused something this minute.
	 */
	private final Set<ByteBuffer> refused = new HashSet<>();

	/**
	 * When this minute started.
	 */
	private long minute;

	/**
	 * Creates the limits.
	 * @param maximum How many connections an address may have at once, or 0
	 * for no limits at all.
	 */
	public AddressLimits(int maximum) {
		this(maximum, System::nanoTime);
	}

	/**
	 * Creates the limits.
	 * @param maximum How many connections an address may have at once, or 0
	 * for no limits at all.
	 * @param clock Gets the time, in nanoseconds since anything.
	 */
	AddressLimits(int maximum, LongSupplier clock) {
		this.maximum = maximum;
		this.clock = clock;
		this.minute = clock.getAsLong();
	}

	/**
	 * Counts a connection, if its address may have another. If so,
	 * {@link #disconnect(InetAddress)} must be called once it is closed.
	 * @param address The address.
	 * @return {@code true} if it may, {@code false} if it is to be closed.
	 */
	public synchronized boolean connect(InetAddress address) {
		if (maximum == 0) {
			return true;
		}
		ByteBuffer key = key(address);
		startMinute();
		if (open.getOrDefault(key, 0) >= maximum || opened.getOrDefault(key, 0) >= (long) maximum * CONNECTIONS_PER_MINUTE) {
			logRefusal(key, address, "connections");
			return false;
		}
		open.merge(key, 1, Integer::sum);
		opened.merge(key, 1, Integer::sum);
		return true;
	}

	/**
	 * Notes that a connection that was counted has closed.
	 * @param address Its address.
	 */
	public synchronized void disconnect(InetAddress address) {
		open.computeIfPresent(key(address), (key, count) -> count == 1 ? null : count - 1);
	}

	/**
	 * Checks if an address may try to log in.
	 * @param address The address.
	 * @return {@code false} if it has tried too many wrong passwords.
	 */
	public synchronized boolean mayLogIn(InetAddress address) {
		startMinute();
		ByteBuffer key = key(address);
		if (failedLogins.getOrDefault(key, 0) < FAILED_LOGINS) {
			return true;
		}
		logRefusal(key, address, "wrong passwords");
		return false;
	}

	/**
	 * Notes that an address has tried a wrong password.
	 * @param address The address.
	 */
	public synchronized void loginFailed(InetAddress address) {
		if (maximum != 0) {
			startMinute();
			failedLogins.merge(key(address), 1, Integer::sum);
		}
	}

	/**
	 * Forgets what happened in the last minute, if it is over.
	 */
	private void startMinute() {
		long now = clock.getAsLong();
		if (now - minute >= TimeUnit.MINUTES.toNanos(1)) {
			minute = now;
			opened.clear();
			failedLogins.clear();
			refused.clear();
		}
	}

	/**
	 * Logs that an address is refused something, once a minute: it may try
	 * thousands of times.
	 * @param key The address's key.
	 * @param address The address.
	 * @param what What it has too many of.
	 */
	private void logRefusal(ByteBuffer key, InetAddress address, String what) {
		if (refused.add(key)) {
			logger.warning("Too many " + what + " from " + address.getHostAddress() + ", refusing more for now.");
		}
	}

	/**
	 * Gets what an address is known by here.
	 * @param address The address.
	 * @return The bytes of it that count.
	 */
	private static ByteBuffer key(InetAddress address) {
		byte[] bytes = address.getAddress();
		return ByteBuffer.wrap(bytes, 0, Math.min(bytes.length, SIGNIFICANT_BYTES));
	}

	/**
	 * Gets how much is remembered (for tests).
	 * @return The number of things.
	 */
	synchronized int size() {
		return open.size() + opened.size() + failedLogins.size() + refused.size();
	}

}
