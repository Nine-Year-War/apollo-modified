package org.apollo.net.codec.login;

import java.security.SecureRandom;
import java.util.List;

import net.burtleburtle.bob.rand.IsaacRandom;

import org.apollo.fs.FileSystemConstants;
import org.apollo.security.IsaacRandomPair;
import org.apollo.security.PlayerCredentials;
import org.apollo.security.RsaKey;
import org.apollo.util.NettyBufferUtil;
import org.apollo.util.StatefulFrameDecoder;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;

/**
 * A {@link StatefulFrameDecoder} which decodes the login request frames.
 * @author Graham
 */
public final class LoginDecoder extends StatefulFrameDecoder<LoginDecoderState> {

	/**
	 * The secure random number generator.
	 */
	private static final SecureRandom random = new SecureRandom();

	/**
	 * How much a client may send between asking to log in and being answered,
	 * in bytes: it is all kept. The real client sends nothing.
	 */
	private static final int MAXIMUM_EARLY = 512;

	/**
	 * The username hash.
	 */
	private int usernameHash;

	/**
	 * The server-side session key.
	 */
	private long serverSeed;

	/**
	 * The reconnecting flag.
	 */
	private boolean reconnecting;

	/**
	 * The login packet length.
	 */
	private int loginLength;

	/**
	 * The key used to decrypt the secure block, or {@code null} if clients
	 * send it unencrypted.
	 */
	private final RsaKey rsaKey;

	/**
	 * Creates the login decoder with the default initial state.
	 * @param rsaKey The key used to decrypt the secure block, or {@code null}
	 * if clients send it unencrypted.
	 */
	public LoginDecoder(RsaKey rsaKey) {
		super(LoginDecoderState.LOGIN_HANDSHAKE);
		this.rsaKey = rsaKey;
	}

	@Override
	protected void decode(ChannelHandlerContext ctx, ByteBuf buffer, List<Object> out, LoginDecoderState state) throws Exception {
		switch (state) {
		case LOGIN_HANDSHAKE -> decodeHandshake(ctx, buffer);
		case LOGIN_HEADER -> decodeHeader(buffer);
		case LOGIN_PAYLOAD -> decodePayload(buffer, out);
		case LOGIN_COMPLETE -> {
			// leave further bytes in the buffer: they are passed on to the game
			// decoder when the login completes and this decoder is removed
			if (buffer.readableBytes() > MAXIMUM_EARLY) {
				buffer.skipBytes(buffer.readableBytes()); // or this would find it again as the channel closes
				throw new Exception("Too much sent before the login was answered");
			}
		}
		}
	}

	/**
	 * Decodes in the handshake state.
	 * @param ctx The channel handler context.
	 * @param buffer The buffer.
	 */
	private void decodeHandshake(ChannelHandlerContext ctx, ByteBuf buffer) {
		if (buffer.isReadable()) {
			usernameHash = buffer.readUnsignedByte();
			serverSeed = random.nextLong();

			ByteBuf resp = ctx.alloc().buffer(17);
			resp.writeByte(LoginConstants.STATUS_EXCHANGE_DATA);
			resp.writeLong(0);
			resp.writeLong(serverSeed);
			ctx.channel().writeAndFlush(resp);

			setState(LoginDecoderState.LOGIN_HEADER);
		}
	}

	/**
	 * Decodes in the header state.
	 * @param buffer The buffer.
	 * @throws Exception if an error occurs.
	 */
	private void decodeHeader(ByteBuf buffer) throws Exception {
		if (buffer.readableBytes() >= 2) {
			int loginType = buffer.readUnsignedByte();

			if (loginType != LoginConstants.TYPE_STANDARD && loginType != LoginConstants.TYPE_RECONNECTION) {
				throw new Exception("Invalid login type");
			}

			reconnecting = loginType == LoginConstants.TYPE_RECONNECTION;

			loginLength = buffer.readUnsignedByte();

			setState(LoginDecoderState.LOGIN_PAYLOAD);
		}
	}

	/**
	 * Decodes in the payload state.
	 * @param buffer The buffer.
	 * @param out The list of decoded messages.
	 * @throws Exception if an error occurs.
	 */
	private void decodePayload(ByteBuf buffer, List<Object> out) throws Exception {
		if (buffer.readableBytes() >= loginLength) {
			// slices are only read within this method, so need no release
			ByteBuf payload = buffer.readSlice(loginLength);
			if (payload.readUnsignedByte() != 0xFF) {
				throw new Exception("Invalid magic id");
			}

			int releaseNumber = payload.readUnsignedShort();

			int lowMemoryFlag = payload.readUnsignedByte();
			if (lowMemoryFlag != 0 && lowMemoryFlag != 1) {
				throw new Exception("Invalid value for low memory flag");
			}

			boolean lowMemory = lowMemoryFlag == 1;

			int[] archiveCrcs = new int[FileSystemConstants.ARCHIVE_COUNT];
			for (int i = 0; i < 9; i++) {
				archiveCrcs[i] = payload.readInt();
			}

			int securePayloadLength = payload.readUnsignedByte();
			if (securePayloadLength != (loginLength - 41)) {
				throw new Exception("Secure payload length mismatch");
			}

			ByteBuf securePayload = payload.readSlice(securePayloadLength);
			if (rsaKey != null) {
				byte[] encrypted = new byte[securePayloadLength];
				securePayload.readBytes(encrypted);
				securePayload = Unpooled.wrappedBuffer(rsaKey.decrypt(encrypted));
			}

			int secureId = securePayload.readUnsignedByte();
			if (secureId != 10) {
				throw new Exception("Invalid secure payload id " + secureId + (rsaKey == null
						? ": the client is probably RSA-encrypting its login - set rsa.modulus and rsa.exponent in data/server.properties"
						: ": the client's RSA key does not match rsa.modulus/rsa.exponent in data/server.properties"));
			}

			long clientSeed = securePayload.readLong();
			long reportedServerSeed = securePayload.readLong();
			if (reportedServerSeed != serverSeed) {
				throw new Exception("Server seed mismatch");
			}

			int uid = securePayload.readInt();

			String username = NettyBufferUtil.readString(securePayload);
			String password = NettyBufferUtil.readString(securePayload);

			if (username.length() > 12 || password.length() > LoginConstants.MAXIMUM_PASSWORD_LENGTH) {
				throw new Exception("Username or password too long");
			}

			int[] seed = new int[4];
			seed[0] = (int) (clientSeed >> 32);
			seed[1] = (int) clientSeed;
			seed[2] = (int) (serverSeed >> 32);
			seed[3] = (int) serverSeed;

			IsaacRandom decodingRandom = new IsaacRandom(seed);
			for (int i = 0; i < seed.length; i++) {
				seed[i] += 50;
			}
			IsaacRandom encodingRandom = new IsaacRandom(seed);

			PlayerCredentials credentials = new PlayerCredentials(username, password, usernameHash, uid);
			IsaacRandomPair randomPair = new IsaacRandomPair(encodingRandom, decodingRandom);

			LoginRequest req = new LoginRequest(credentials, randomPair, lowMemory, reconnecting, releaseNumber, archiveCrcs);

			out.add(req);
			setState(LoginDecoderState.LOGIN_COMPLETE);
		}
	}

}
