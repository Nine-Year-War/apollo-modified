package org.apollo.net.codec.game;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;

import net.burtleburtle.bob.rand.IsaacRandom;

import org.apollo.net.meta.PacketType;
import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * A test for the {@link GamePacketEncoder} class.
 * @author Graham
 */
public class TestGamePacketEncoder {

	/**
	 * Encodes a packet through the encoder.
	 * @param channel The channel holding the encoder.
	 * @param opcode The opcode.
	 * @param type The packet type.
	 * @return The encoded bytes.
	 */
	private static ByteBuf encode(EmbeddedChannel channel, int opcode, PacketType type) {
		ByteBuf payload = Unpooled.copiedBuffer("Hello", StandardCharsets.US_ASCII);
		GamePacket packet = new GamePacket(opcode, type, payload);
		assertTrue(channel.writeOutbound(packet));
		assertEquals(0, packet.refCnt(), "the encoder must release the packet");
		return channel.readOutbound();
	}

	/**
	 * Asserts that the buffer's remaining bytes spell "Hello", then releases
	 * it.
	 * @param buf The buffer.
	 */
	private static void assertHello(ByteBuf buf) {
		assertEquals("Hello", buf.toString(StandardCharsets.US_ASCII));
		buf.release();
	}

	/**
	 * Tests encoding fixed, variable byte and variable short packets.
	 */
	@Test
	public void testEncode() {
		// generates 243, 141, 34, -223, 121...
		IsaacRandom random = new IsaacRandom(new int[] { 0, 0, 0, 0 });
		EmbeddedChannel channel = new EmbeddedChannel(new GamePacketEncoder(random));

		ByteBuf buf = encode(channel, 10, PacketType.FIXED);
		assertEquals(6, buf.readableBytes());
		assertEquals(253, buf.readUnsignedByte());
		assertHello(buf);

		buf = encode(channel, 9, PacketType.VARIABLE_BYTE);
		assertEquals(7, buf.readableBytes());
		assertEquals(150, buf.readUnsignedByte());
		assertEquals(5, buf.readUnsignedByte());
		assertHello(buf);

		buf = encode(channel, 0, PacketType.VARIABLE_SHORT);
		assertEquals(8, buf.readableBytes());
		assertEquals(34, buf.readUnsignedByte());
		assertEquals(5, buf.readUnsignedShort());
		assertHello(buf);

		assertFalse(channel.finish());
	}

}
