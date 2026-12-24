package org.apollo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests {@link ServerConfig}.
 */
public final class TestServerConfig {

	/**
	 * Settings that need nothing else but how many connections an address may
	 * have.
	 */
	private static final String SETTINGS = "release=317\ncache=377\nservice.port=1\njaggrab.port=2\nhttp.port=3\n";

	/**
	 * Where the settings are written.
	 */
	@TempDir
	Path directory;

	/**
	 * Reads settings.
	 * @param settings The settings.
	 * @return What they come to.
	 * @throws IOException if they cannot be written, or read.
	 */
	private ServerConfig load(String settings) throws IOException {
		return ServerConfig.load(Files.writeString(directory.resolve("server.properties"), settings));
	}

	/**
	 * Tests the settings the server comes with: each address is limited, and
	 * by no less than a house full of players needs.
	 * @throws IOException if they cannot be read.
	 */
	@Test
	public void testDefaults() throws IOException {
		assertTrue(ServerConfig.load(ServerConfig.DEFAULT_PATH).connectionsPerAddress() >= 20);
	}

	/**
	 * Tests how many connections an address may have.
	 * @throws IOException if the settings cannot be written, or read.
	 */
	@Test
	public void testConnectionsPerAddress() throws IOException {
		assertEquals(7, load(SETTINGS + "connections.per.address=7").connectionsPerAddress());
		assertEquals(0, load(SETTINGS + "connections.per.address=0").connectionsPerAddress());
		for (String wrong : new String[] { "", "connections.per.address=", "connections.per.address=-1", "connections.per.address=many" }) {
			assertThrows(IllegalArgumentException.class, () -> load(SETTINGS + wrong), wrong);
		}
	}

}
