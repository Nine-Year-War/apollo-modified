package org.apollo.security;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * What is kept of a player's password: enough to tell whether a password is
 * theirs, but not what it is.
 * <p>
 * It is a salted PBKDF2 hash. Working one out is slow on purpose (about a
 * twentieth of a second), so that whoever gets hold of players' files cannot
 * try passwords quickly. That makes {@link #of} and {@link #matches} far too
 * slow for the game thread.
 * <p>
 * Capital letters do not matter in a password, as they did not in the game.
 */
public final class PasswordHash {

	/**
	 * The algorithm.
	 */
	private static final String ALGORITHM = "PBKDF2WithHmacSHA256";

	/**
	 * How many iterations a new hash takes: what OWASP recommends for this
	 * algorithm. As computers get faster it can be raised, and players' hashes
	 * are made again as they log in (see {@link #isOutdated}).
	 */
	private static final int ITERATIONS = 600_000;

	/**
	 * The most iterations a hash that is read may have. More than this server
	 * will ever use, but few enough that a damaged file cannot keep a thread
	 * busy for minutes.
	 */
	private static final int MAXIMUM_ITERATIONS = 10_000_000;

	/**
	 * How long the salt and the key are, in bytes. Players' files do not say,
	 * so other lengths need a new file format.
	 */
	private static final int SALT_LENGTH = 16, KEY_LENGTH = 32;

	/**
	 * Where salts come from.
	 */
	private static final SecureRandom random = new SecureRandom();

	/**
	 * How many iterations the key took.
	 */
	private final int iterations;

	/**
	 * The salt: random, so that the same password is a different key for
	 * everyone who has it.
	 */
	private final byte[] salt;

	/**
	 * The key worked out from the password.
	 */
	private final byte[] key;

	/**
	 * Creates the hash.
	 * @param iterations How many iterations the key took.
	 * @param salt The salt.
	 * @param key The key.
	 */
	private PasswordHash(int iterations, byte[] salt, byte[] key) {
		this.iterations = iterations;
		this.salt = salt;
		this.key = key;
	}

	/**
	 * Hashes a password. Slow: not for the game thread.
	 * @param password The password.
	 * @return The hash.
	 */
	public static PasswordHash of(String password) {
		byte[] salt = new byte[SALT_LENGTH];
		random.nextBytes(salt);
		return new PasswordHash(ITERATIONS, salt, derive(password, salt, ITERATIONS));
	}

	/**
	 * Reads a hash.
	 * @param in Where to read it from.
	 * @return The hash.
	 * @throws IOException if an I/O error occurs, or it is not one.
	 */
	public static PasswordHash read(DataInput in) throws IOException {
		int iterations = in.readInt();
		if (iterations < 1 || iterations > MAXIMUM_ITERATIONS) {
			throw new IOException("not a password hash: " + iterations + " iterations");
		}
		byte[] salt = new byte[SALT_LENGTH];
		in.readFully(salt);
		byte[] key = new byte[KEY_LENGTH];
		in.readFully(key);
		return new PasswordHash(iterations, salt, key);
	}

	/**
	 * Writes the hash.
	 * @param out Where to write it.
	 * @throws IOException if an I/O error occurs.
	 */
	public void write(DataOutput out) throws IOException {
		out.writeInt(iterations);
		out.write(salt);
		out.write(key);
	}

	/**
	 * Checks a password. Slow: not for the game thread.
	 * @param password The password.
	 * @return {@code true} if this is its hash.
	 */
	public boolean matches(String password) {
		return MessageDigest.isEqual(key, derive(password, salt, iterations));
	}

	/**
	 * Gets whether a hash made now would be harder to guess the password of.
	 * @return {@code true} if so.
	 */
	public boolean isOutdated() {
		return iterations < ITERATIONS;
	}

	/**
	 * Works out the key for a password.
	 * @param password The password.
	 * @param salt The salt.
	 * @param iterations How many iterations to take.
	 * @return The key.
	 */
	private static byte[] derive(String password, byte[] salt, int iterations) {
		PBEKeySpec spec = new PBEKeySpec(password.toLowerCase(Locale.ROOT).toCharArray(), salt, iterations, KEY_LENGTH * Byte.SIZE);
		try {
			return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("every Java runtime has " + ALGORITHM, e);
		} finally {
			spec.clearPassword();
		}
	}

	@Override
	public String toString() {
		return "PasswordHash"; // never log what is in it
	}

}
