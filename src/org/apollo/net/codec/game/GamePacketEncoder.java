package org.apollo.net.codec.game;

import net.burtleburtle.bob.rand.IsaacRandom;

import org.apollo.net.meta.PacketType;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.EncoderException;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * A {@link MessageToByteEncoder} which encodes in-game packets, encrypting
 * each opcode with the ISAAC cipher. Packets are encoded on the channel's
 * event loop in the order they were written, which keeps the cipher in step
 * with the client.
 * @author Graham
 */
public final class GamePacketEncoder extends MessageToByteEncoder<GamePacket> {

	/**
	 * The random number generator.
	 */
	private final IsaacRandom random;

	/**
	 * Creates the {@link GamePacketEncoder}.
	 * @param random The random number generator.
	 */
	public GamePacketEncoder(IsaacRandom random) {
		this.random = random;
	}

	@Override
	protected void encode(ChannelHandlerContext ctx, GamePacket packet, ByteBuf out) {
		PacketType type = packet.getType();
		int payloadLength = packet.getLength();

		if (type == PacketType.VARIABLE_BYTE && payloadLength >= 256) {
			throw new EncoderException("Payload too long for variable byte packet");
		} else if (type == PacketType.VARIABLE_SHORT && payloadLength >= 65536) {
			throw new EncoderException("Payload too long for variable short packet");
		}

		out.writeByte((packet.getOpcode() + random.nextInt()) & 0xFF);
		if (type == PacketType.VARIABLE_BYTE) {
			out.writeByte(payloadLength);
		} else if (type == PacketType.VARIABLE_SHORT) {
			out.writeShort(payloadLength);
		}

		ByteBuf payload = packet.getPayload();
		out.writeBytes(payload, payload.readerIndex(), payloadLength);
	}

}
