package org.apollo.util;

/**
 * A class which contains name-related utility methods.
 * @author Graham
 */
public final class NameUtil {

	/**
	 * The most characters a name has.
	 */
	public static final int MAXIMUM_LENGTH = 12;

	/**
	 * An array of valid characters in a player name encoded as a long.
	 */
	private static final char[] NAME_CHARS = {
		'_', 'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'j', 'k', 'l',
		'm', 'n', 'o', 'p', 'q', 'r', 's', 't', 'u', 'v', 'w', 'x', 'y',
		'z', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '!', '@',
		'#', '$', '%', '^', '&', '*', '(', ')', '-', '+', '=', ':', ';',
		'.', '>', '<', ',', '"', '[', ']', '|', '?', '/', '`'
	};

	/**
	 * Gets whether a name is one a player can have: up to
	 * {@value #MAXIMUM_LENGTH} letters, digits, spaces and underscores, with
	 * no space or underscore at either end (those are lost when the name is
	 * encoded, so "bob " would be the same player as "bob").
	 * @param name The name.
	 * @return {@code true} if it is.
	 */
	public static boolean isValidName(String name) {
		if (name.isEmpty() || name.length() > MAXIMUM_LENGTH) {
			return false;
		}
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			if (c == ' ' || c == '_') {
				if (i == 0 || i == name.length() - 1) {
					return false;
				}
			} else if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9')) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Converts a player name to a long.
	 * @param name The player name.
	 * @return The long.
	 */
	public static long encodeBase37(String name) {
		if (name.length() > MAXIMUM_LENGTH) {
			throw new IllegalArgumentException("name too long");
		}
		long l = 0L;
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			l *= 37L;
			if (c >= 'A' && c <= 'Z') {
				l += (1 + c) - 65;
			} else if (c >= 'a' && c <= 'z') {
				l += (1 + c) - 97;
			} else if (c >= '0' && c <= '9') {
				l += (27 + c) - 48;
			}
		}
		for (; l % 37L == 0L && l != 0L; l /= 37L);
		return l;
	}

	/**
	 * Converts a long to a player name.
	 * @param l The long.
	 * @return The player name.
	 */
	public static String decodeBase37(long l) {
		int i = 0;
		char[] chars = new char[12];
		while (l != 0L) {
			long tmp = l;
			l /= 37L;
			chars[11 - i++] = NAME_CHARS[(int) (tmp - l * 37L)];
		}
		return new String(chars, 12 - i, i);
	}

	/**
	 * Default private constructor to prevent instantiation.
	 */
	private NameUtil() {

	}

}
