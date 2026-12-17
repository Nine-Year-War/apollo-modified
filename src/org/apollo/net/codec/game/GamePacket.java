package org.apollo.net.codec.game;

import org.apollo.net.meta.PacketType;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.DefaultByteBufHolder;

/**
 * Represents a single packet used in the in-game protocol.
 * <p>
 * The payload is reference counted: Netty's codecs release it once the packet
 * has been decoded into an event or encoded onto the wire.
 * @author Graham
 */
public final class GamePacket extends DefaultByteBufHolder {

	/**
	 * The opcode.
	 */
	private final int opcode;

	/**
	 * The packet type.
	 */
	private final PacketType type;

	/**
	 * The length.
	 */
	private final int length;

	/**
	 * Creates the game packet.
	 * @param opcode The opcode.
	 * @param type The packet type.
	 * @param payload The payload.
	 */
	public GamePacket(int opcode, PacketType type, ByteBuf payload) {
		super(payload);
		this.opcode = opcode;
		this.type = type;
		this.length = payload.readableBytes();
	}

	/**
	 * Gets the opcode.
	 * @return The opcode.
	 */
	public int getOpcode() {
		return opcode;
	}

	/**
	 * Gets the payload length.
	 * @return The payload length.
	 */
	public int getLength() {
		return length;
	}

	/**
	 * Gets the payload.
	 * @return The payload.
	 */
	public ByteBuf getPayload() {
		return content();
	}

	/**
	 * Gets the packet type.
	 * @return The packet type.
	 */
	public PacketType getType() {
		return type;
	}

	@Override
	public GamePacket replace(ByteBuf content) {
		return new GamePacket(opcode, type, content);
	}

	@Override
	public String toString() {
		return "GamePacket[opcode=" + opcode + ", type=" + type + ", length=" + length + "]";
	}

}
