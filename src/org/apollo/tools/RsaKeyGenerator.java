package org.apollo.tools;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

/**
 * Generates an RSA key pair for the login protocol, printing the values for
 * {@code data/server.properties} and for the client.
 * <p>
 * Usage: {@code java -cp apollo.jar org.apollo.tools.RsaKeyGenerator [bits]}
 */
public final class RsaKeyGenerator {

	/**
	 * The default key size. The encrypted block must fit in the login packet,
	 * whose length is a single byte, so keys above about 1600 bits will not
	 * work with the 317/377 protocol.
	 */
	private static final int DEFAULT_BITS = 1024;

	/**
	 * The entry point of the application.
	 * @param args The command-line arguments: optionally the key size in bits.
	 * @throws Exception if the key pair cannot be generated.
	 */
	public static void main(String[] args) throws Exception {
		int bits = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_BITS;
		if (bits < 512 || bits > 1600) {
			System.err.println("The key size must be between 512 and 1600 bits.");
			System.exit(1);
		}

		KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
		generator.initialize(bits);
		KeyPair pair = generator.generateKeyPair();
		RSAPublicKey publicKey = (RSAPublicKey) pair.getPublic();
		RSAPrivateKey privateKey = (RSAPrivateKey) pair.getPrivate();

		System.out.println("# Server: put these in data/server.properties (keep the exponent private).");
		System.out.println("rsa.modulus=" + privateKey.getModulus());
		System.out.println("rsa.exponent=" + privateKey.getPrivateExponent());
		System.out.println();
		System.out.println("# Client: replace the RSA modulus and public exponent constants with these.");
		System.out.println("modulus  = " + publicKey.getModulus());
		System.out.println("exponent = " + publicKey.getPublicExponent());
	}

	/**
	 * Default private constructor to prevent instantiation.
	 */
	private RsaKeyGenerator() {

	}

}
