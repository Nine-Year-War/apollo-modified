package org.apollo.net;

/**
 * Holds various network-related constants such as port numbers.
 * @author Graham
 */
public final class NetworkConstants {

	/**
	 * The service port.
	 */
	public static final int SERVICE_PORT = 43594;

	/**
	 * The JAGGRAB port.
	 */
	public static final int JAGGRAB_PORT = 43595;

	/**
	 * The HTTP port.
	 */
	public static final int HTTP_PORT = 80;

	/**
	 * The terminator of a string.
	 */
	public static final int STRING_TERMINATOR = 10;

	/**
	 * The number of seconds before a connection becomes idle.
	 */
	public static final int IDLE_TIME = 15;

	/**
	 * How much may wait to be sent to a game client, in bytes, before it is
	 * cut off: all of it takes up memory that every connection shares. A
	 * client that keeps up has far less waiting. The most one can have is the
	 * twenty files it asks for ahead, the largest of which is 19 KB.
	 */
	public static final int MAXIMUM_UNSENT = 512 * 1024;

	/**
	 * How long a client has from connecting to being in the game, or loading
	 * files, in seconds: as long as the real one waits for an answer.
	 */
	public static final int LOGIN_TIME = 30;

	/**
	 * How long a client has to ask for a file by JAGGRAB or HTTP and get it,
	 * in seconds. The largest, 540 KB, takes a modem that long.
	 */
	public static final int FILE_TIME = 120;

	/**
	 * Default private constructor to prevent instantiation by other classes.
	 */
	private NetworkConstants() {

	}

}
