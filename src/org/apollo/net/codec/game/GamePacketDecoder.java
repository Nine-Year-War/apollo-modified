package org.apollo.net.codec.game;

import java.util.List;

import net.burtleburtle.bob.rand.IsaacRandom;

import org.apollo.net.meta.PacketMetaData;
import org.apollo.net.meta.PacketType;
import org.apollo.net.release.Release;
import org.apollo.util.StatefulFrameDecoder;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;

/**
 * A {@link StatefulFrameDecoder} which decodes game packets.
 * @author Graham
 */
public final class GamePacketDecoder extends StatefulFrameDecoder<GameDecoderState> {

	/**
	 * The current release.
	 */
	private final Release release;

	/**
	 * The random number generator.
	 */
	private final IsaacRandom random;

	/**
	 * The current opcode.
	 */
	private int opcode;

	/**
	 * The packet type.
	 */
	private PacketType type;

	/**
	 * The current length.
	 */
	private int length;

	/**
	 * Creates the {@link GamePacketDecoder}.
	 * @param random The random number generator.
	 * @param release The current release.
	 */
	public GamePacketDecoder(IsaacRandom random, Release release) {
		super(GameDecoderState.GAME_OPCODE);
		this.random = random;
		this.release = release;
	}

	@Override
	protected void decode(ChannelHandlerContext ctx, ByteBuf buffer, List<Object> out, GameDecoderState state) throws Exception {
		switch (state) {
		case GAME_OPCODE -> decodeOpcode(buffer, out);
		case GAME_LENGTH -> decodeLength(buffer, out);
		case GAME_PAYLOAD -> decodePayload(buffer, out);
		}
	}

	/**
	 * Decodes in the opcode state.
	 * @param buffer The buffer.
	 * @param out The list of decoded packets.
	 * @throws Exception if an error occurs.
	 */
	private void decodeOpcode(ByteBuf buffer, List<Object> out) throws Exception {
		if (buffer.isReadable()) {
			int encryptedOpcode = buffer.readUnsignedByte();
			opcode = (encryptedOpcode - random.nextInt()) & 0xFF;

			PacketMetaData metaData = release.getIncomingPacketMetaData(opcode);
			if (metaData == null) {
				throw new Exception("Illegal opcode: " + opcode);
			}


			type = metaData.getType();
			switch (type) {
			case FIXED:
				length = metaData.getLength();
				if (length == 0) {
					decodeZeroLengthPacket(out);
				} else {
					setState(GameDecoderState.GAME_PAYLOAD);
				}
				break;
			case VARIABLE_BYTE:
				setState(GameDecoderState.GAME_LENGTH);
				break;
			default:
				throw new Exception("Illegal packet type: " + type);
			}
		}
	}

	/**
	 * Decodes in the length state.
	 * @param buffer The buffer.
	 * @param out The list of decoded packets.
	 */
	private void decodeLength(ByteBuf buffer, List<Object> out) {
		if (buffer.isReadable()) {
			length = buffer.readUnsignedByte();
			if (length == 0) {
				decodeZeroLengthPacket(out);
			} else {
				setState(GameDecoderState.GAME_PAYLOAD);
			}
		}
	}

	/**
	 * Decodes in the payload state.
	 * @param buffer The buffer.
	 * @param out The list of decoded packets.
	 */
	private void decodePayload(ByteBuf buffer, List<Object> out) {
		if (buffer.readableBytes() >= length) {
			// released by the GameEventDecoder once the packet is decoded
			ByteBuf payload = buffer.readRetainedSlice(length);
			setState(GameDecoderState.GAME_OPCODE);
			out.add(new GamePacket(opcode, type, payload));
		}
	}

	/**
	 * Decodes a zero length packet.
	 * @param out The list of decoded packets.
	 */
	private void decodeZeroLengthPacket(List<Object> out) {
		setState(GameDecoderState.GAME_OPCODE);
		out.add(new GamePacket(opcode, type, Unpooled.EMPTY_BUFFER));
	}

}
