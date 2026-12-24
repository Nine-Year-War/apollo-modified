package org.apollo;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.apollo.net.release.Release;
import org.apollo.security.RsaKey;

/**
 * The server's start-up configuration, read from {@code data/server.properties}.
 * <p>
 * Any value can be overridden with a JVM system property of the same name
 * prefixed with {@code apollo.}, e.g. {@code -Dapollo.http.port=8080}.
 * @param release The client protocol (packet format) release, e.g. 317.
 * @param cache The revision of the game cache in {@code data/fs/<cache>} that
 * is loaded for definitions and served to clients by the update server. It may
 * differ from the release: a 317-protocol client can run on a 377 cache.
 * @param servicePort The port of the game/update service listener.
 * @param jagGrabPort The port of the JAGGRAB listener.
 * @param httpPort The port of the HTTP listener.
 * @param connectionsPerAddress How many connections one address may have at
 * once, or 0 for no limits on what one address does.
 * @param rsaKey The private key used to decrypt login requests, or
 * {@code null} if clients send them unencrypted.
 */
public record ServerConfig(int release, int cache, int servicePort, int jagGrabPort, int httpPort,
		int connectionsPerAddress, RsaKey rsaKey) {

	/**
	 * The default location of the configuration file.
	 */
	public static final Path DEFAULT_PATH = Path.of("data", "server.properties");

	/**
	 * The prefix of system properties which override file values.
	 */
	private static final String OVERRIDE_PREFIX = "apollo.";

	/**
	 * Loads the configuration from the specified file, applying any system
	 * property overrides.
	 * @param path The properties file.
	 * @return The configuration.
	 * @throws IOException if the file could not be read.
	 * @throws IllegalArgumentException if a value is missing or invalid.
	 */
	public static ServerConfig load(Path path) throws IOException {
		Properties properties = new Properties();
		try (InputStream is = Files.newInputStream(path)) {
			properties.load(is);
		}

		int release = integer(properties, "release");
		int cache = integer(properties, "cache");
		int servicePort = port(properties, "service.port");
		int jagGrabPort = port(properties, "jaggrab.port");
		int httpPort = port(properties, "http.port");
		int connectionsPerAddress = integer(properties, "connections.per.address");
		if (connectionsPerAddress < 0) {
			throw new IllegalArgumentException("connections.per.address is out of range: " + connectionsPerAddress);
		}
		return new ServerConfig(release, cache, servicePort, jagGrabPort, httpPort, connectionsPerAddress, rsaKey(properties));
	}

	/**
	 * Reads the optional RSA key: both values, or neither, must be set.
	 * @param properties The file properties.
	 * @return The key, or {@code null} if login encryption is disabled.
	 */
	private static RsaKey rsaKey(Properties properties) {
		String modulus = string(properties, "rsa.modulus");
		String exponent = string(properties, "rsa.exponent");
		if (modulus.isEmpty() && exponent.isEmpty()) {
			return null;
		} else if (modulus.isEmpty() || exponent.isEmpty()) {
			throw new IllegalArgumentException("set both rsa.modulus and rsa.exponent, or neither");
		}
		try {
			return new RsaKey(new BigInteger(modulus), new BigInteger(exponent));
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("rsa.modulus and rsa.exponent must be decimal integers", e);
		}
	}

	/**
	 * Reads an optional string value.
	 * @param properties The file properties.
	 * @param key The key.
	 * @return The value, or an empty string if it is not set.
	 */
	private static String string(Properties properties, String key) {
		String value = System.getProperty(OVERRIDE_PREFIX + key, properties.getProperty(key));
		return value == null ? "" : value.strip();
	}

	/**
	 * Reads an integer value.
	 * @param properties The file properties.
	 * @param key The key.
	 * @return The value.
	 */
	private static int integer(Properties properties, String key) {
		String value = System.getProperty(OVERRIDE_PREFIX + key, properties.getProperty(key));
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("missing configuration value: " + key);
		}
		try {
			return Integer.parseInt(value.strip());
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("invalid number for " + key + ": " + value, e);
		}
	}

	/**
	 * Reads a TCP port value.
	 * @param properties The file properties.
	 * @param key The key.
	 * @return The port.
	 */
	private static int port(Properties properties, String key) {
		int port = integer(properties, key);
		if (port < 1 || port > 65535) {
			throw new IllegalArgumentException(key + " is out of range: " + port);
		}
		return port;
	}

	/**
	 * Gets the fully-qualified class name of the configured {@link Release}.
	 * @return The release class name.
	 */
	public String releaseClassName() {
		return "org.apollo.net.release.r" + release + ".Release" + release;
	}

	/**
	 * Gets the directory holding the configured game cache.
	 * @return The cache directory.
	 */
	public Path cacheDirectory() {
		return Path.of("data", "fs", Integer.toString(cache));
	}

}
