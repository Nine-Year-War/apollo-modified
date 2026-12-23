package org.apollo.security;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;

/**
 * Tests that a hash knows its password, and gives nothing else away.
 */
public final class TestPasswordHash {

	/**
	 * Tests which passwords match: capitals do not matter, as they never did
	 * in the game, and everything else does.
	 */
	@Test
	public void testMatches() {
		PasswordHash hash = PasswordHash.of("Hunter2 \u00a3");
		assertTrue(hash.matches("Hunter2 \u00a3"));
		assertTrue(hash.matches("hUNTER2 \u00a3"));
		for (String wrong : new String[] { "", "hunter2", "hunter2 \u00a3 ", " hunter2 \u00a3", "hunter2 $", "hunter3 \u00a3" }) {
			assertFalse(hash.matches(wrong), "'" + wrong + "'");
		}
	}

	/**
	 * Tests an account that was made with no password at all, which the
	 * server has always let in.
	 */
	@Test
	public void testNoPassword() {
		PasswordHash hash = PasswordHash.of("");
		assertTrue(hash.matches(""));
		assertFalse(hash.matches(" "));
	}

	/**
	 * Tests that two players with the same password cannot be told to have it
	 * from their hashes.
	 * @throws IOException if an I/O error occurs.
	 */
	@Test
	public void testSalted() throws IOException {
		assertNotEquals(HexFormat.of().formatHex(write(PasswordHash.of("password"))), HexFormat.of().formatHex(write(PasswordHash.of("password"))));
	}

	/**
	 * Tests a hash worked out elsewhere (with Python's hashlib), so that
	 * nothing changes what is in players' files without a test noticing.
	 * @throws IOException if an I/O error occurs.
	 */
	@Test
	public void testKnownHash() throws IOException {
		byte[] written = HexFormat.of().parseHex("000003e8" + "000102030405060708090a0b0c0d0e0f" + "25eb86acc76e43018f18b9a8f90c2fed462d1c799e83d48ae3d7c69046a60b67");
		PasswordHash hash = read(written);
		assertTrue(hash.matches("Password"));
		assertFalse(hash.matches("passwore"));
		assertArrayEquals(written, write(hash));
	}

	/**
	 * Tests that a hash made when computers were slower asks to be made again,
	 * and a new one does not.
	 * @throws IOException if an I/O error occurs.
	 */
	@Test
	public void testOutdated() throws IOException {
		byte[] written = write(PasswordHash.of("password"));
		assertFalse(read(written).isOutdated());
		written[3]--; // one iteration fewer
		assertTrue(read(written).isOutdated());
	}

	/**
	 * Tests that a damaged file cannot make checking a password take for ever,
	 * or mean nothing.
	 */
	@Test
	public void testImpossibleIterations() {
		for (int iterations : new int[] { 0, -1, Integer.MIN_VALUE, Integer.MAX_VALUE }) {
			byte[] written = new byte[4 + 16 + 32];
			for (int i = 0; i < 4; i++) {
				written[i] = (byte) (iterations >> (24 - 8 * i));
			}
			assertThrows(IOException.class, () -> read(written), iterations + " iterations");
		}
	}

	/**
	 * Tests that nothing of a hash ends up in a log.
	 */
	@Test
	public void testToString() {
		assertEquals("PasswordHash", PasswordHash.of("password").toString());
	}

	/**
	 * Writes a hash.
	 * @param hash The hash.
	 * @return What is written.
	 * @throws IOException if an I/O error occurs.
	 */
	private static byte[] write(PasswordHash hash) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		hash.write(new DataOutputStream(bytes));
		return bytes.toByteArray();
	}

	/**
	 * Reads a hash.
	 * @param written What was written.
	 * @return The hash.
	 * @throws IOException if an I/O error occurs.
	 */
	private static PasswordHash read(byte[] written) throws IOException {
		return PasswordHash.read(new DataInputStream(new ByteArrayInputStream(written)));
	}

}
