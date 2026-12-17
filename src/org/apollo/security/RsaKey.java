package org.apollo.security;

import java.math.BigInteger;
import java.util.Objects;

/**
 * The server's private RSA key, used to decrypt the secure block of the login
 * request when the client encrypts it (as an unmodified 317 client does).
 * <p>
 * The client must hold the matching public key: the same modulus and the
 * public exponent (usually 65537). Use
 * {@link org.apollo.tools.RsaKeyGenerator} to create a pair.
 * @param modulus The modulus.
 * @param exponent The private exponent.
 */
public record RsaKey(BigInteger modulus, BigInteger exponent) {

	/**
	 * Creates the key.
	 * @param modulus The modulus.
	 * @param exponent The private exponent.
	 */
	public RsaKey {
		Objects.requireNonNull(modulus, "modulus");
		Objects.requireNonNull(exponent, "exponent");
	}

	/**
	 * Decrypts a block the client encrypted with the matching public key.
	 * @param encrypted The encrypted bytes, as sent by the client.
	 * @return The decrypted bytes.
	 */
	public byte[] decrypt(byte[] encrypted) {
		return new BigInteger(encrypted).modPow(exponent, modulus).toByteArray();
	}

	@Override
	public String toString() {
		return "RsaKey[" + modulus.bitLength() + " bits]"; // never log the exponent
	}

}
