package org.apollo.net.codec.login;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import org.apollo.security.RsaKey;
import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;

/**
 * Tests the {@link LoginDecoder} with unencrypted and RSA-encrypted logins, as
 * a 317 client sends them.
 */
public class TestLoginDecoder {

	/**
	 * The client's seed.
	 */
	private static final long CLIENT_SEED = 0x1122334455667788L;

	/**
	 * Builds the client's secure block.
	 * @param serverSeed The server seed.
	 * @return The block.
	 */
	private static byte[] secureBlock(long serverSeed) {
		ByteBuf block = Unpooled.buffer();
		block.writeByte(10);
		block.writeLong(CLIENT_SEED);
		block.writeLong(serverSeed);
		block.writeInt(99);
		block.writeBytes("tester\npassword\n".getBytes(StandardCharsets.US_ASCII));
		byte[] bytes = new byte[block.readableBytes()];
		block.readBytes(bytes);
		return bytes;
	}

	/**
	 * Performs a login through the decoder.
	 * @param type The type of login.
	 * @param serverKey The server's key, or {@code null}.
	 * @param clientModulus The client's modulus, or {@code null} to send the
	 * block unencrypted.
	 * @param clientExponent The client's public exponent.
	 * @return The decoded request.
	 */
	private static LoginRequest login(int type, RsaKey serverKey, BigInteger clientModulus, BigInteger clientExponent) {
		EmbeddedChannel channel = new EmbeddedChannel(new LoginDecoder(serverKey));
		LoginRequest request = login(channel, type, clientModulus, clientExponent);
		channel.finishAndReleaseAll();
		return request;
	}

	/**
	 * Tests a client that goes on sending while its login is dealt with: a
	 * little is kept, for the game, and a client that sends more is cut off
	 * instead of having all of it kept.
	 */
	@Test
	public void testSendingWhilstLoggingIn() {
		EmbeddedChannel channel = new EmbeddedChannel(new LoginDecoder(null));
		login(channel, LoginConstants.TYPE_STANDARD, null, null);
		channel.writeInbound(Unpooled.wrappedBuffer(new byte[] { 1, 2, 3 }));
		channel.pipeline().remove(LoginDecoder.class);
		ByteBuf kept = channel.readInbound();
		assertEquals(3, kept.readableBytes(), "what came early is for the next decoder");
		kept.release();

		EmbeddedChannel flood = new EmbeddedChannel(new LoginDecoder(null));
		login(flood, LoginConstants.TYPE_STANDARD, null, null);
		int[] sent = { 0 };
		assertThrows(DecoderException.class, () -> {
			for (; sent[0] < 1_000_000; sent[0] += 100) {
				flood.writeInbound(Unpooled.buffer().writeZero(100));
			}
		});
		assertTrue(sent[0] <= 1000, sent[0] + " bytes were kept");
		flood.finishAndReleaseAll();
	}

	/**
	 * Sends a login through a channel.
	 * @param channel The channel.
	 * @param type The type of login.
	 * @param clientModulus The modulus the client encrypts with, or {@code null}.
	 * @param clientExponent The exponent the client encrypts with, or {@code null}.
	 * @return The request it was decoded to.
	 */
	private static LoginRequest login(EmbeddedChannel channel, int type, BigInteger clientModulus, BigInteger clientExponent) {
		channel.writeInbound(Unpooled.wrappedBuffer(new byte[] { 3 })); // username hash
		ByteBuf exchange = channel.readOutbound();
		exchange.skipBytes(9);
		long serverSeed = exchange.readLong();
		exchange.release();

		byte[] secure = secureBlock(serverSeed);
		if (clientModulus != null) {
			// what the 317 client's Stream.doKeys() does
			secure = new BigInteger(secure).modPow(clientExponent, clientModulus).toByteArray();
		}

		ByteBuf login = Unpooled.buffer();
		login.writeByte(type);
		login.writeByte(41 + secure.length);
		login.writeByte(0xFF);
		login.writeShort(317);
		login.writeByte(1); // low memory
		login.writeZero(9 * 4);
		login.writeByte(secure.length);
		login.writeBytes(secure);
		channel.writeInbound(login);

		return channel.readInbound();
	}

	/**
	 * Tests an unencrypted login with encryption disabled.
	 */
	@Test
	public void testPlaintextLogin() {
		LoginRequest request = login(LoginConstants.TYPE_STANDARD, null, null, null);
		assertEquals("tester", request.getCredentials().getUsername());
		assertEquals("password", request.getCredentials().getPassword());
		assertEquals(317, request.getReleaseNumber());
		assertTrue(request.isLowMemory());
		assertFalse(request.isReconnecting());
	}

	/**
	 * Tests that a client logging in again by itself, after losing its
	 * connection, is told apart from a player logging in.
	 */
	@Test
	public void testReconnection() {
		LoginRequest request = login(LoginConstants.TYPE_RECONNECTION, null, null, null);
		assertEquals("tester", request.getCredentials().getUsername());
		assertTrue(request.isReconnecting());
	}

	/**
	 * Tests an RSA-encrypted login with the matching server key, and the clear
	 * error given when encryption is not configured.
	 * @throws Exception if the key pair cannot be generated.
	 */
	@Test
	public void testRsaLogin() throws Exception {
		KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
		generator.initialize(1024);
		var pair = generator.generateKeyPair();
		RSAPublicKey publicKey = (RSAPublicKey) pair.getPublic();
		RSAPrivateKey privateKey = (RSAPrivateKey) pair.getPrivate();
		RsaKey serverKey = new RsaKey(privateKey.getModulus(), privateKey.getPrivateExponent());

		LoginRequest request = login(LoginConstants.TYPE_STANDARD, serverKey, publicKey.getModulus(), publicKey.getPublicExponent());
		assertEquals("tester", request.getCredentials().getUsername());
		assertEquals("password", request.getCredentials().getPassword());

		// without the key the login is always rejected; the hint is given unless
		// the ciphertext happens (about 1 time in 512) to start with the
		// plaintext marker byte, when the seed check rejects it instead
		DecoderException e = assertThrows(DecoderException.class, () -> login(LoginConstants.TYPE_STANDARD, null, publicKey.getModulus(), publicKey.getPublicExponent()));
		if (!e.getMessage().contains("Server seed mismatch")) {
			assertTrue(e.getMessage().contains("rsa.modulus"), e.getMessage());
		}
	}

}
