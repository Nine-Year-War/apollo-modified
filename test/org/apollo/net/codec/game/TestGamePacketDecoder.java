package org.apollo.net.codec.game;

import static org.junit.jupiter.api.Assertions.*;

import java.util.stream.IntStream;

import net.burtleburtle.bob.rand.IsaacRandom;

import org.apollo.net.meta.PacketMetaData;
import org.apollo.net.meta.PacketType;
import org.apollo.net.release.Release;
import org.apollo.net.release.r317.Release317;
import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * A test for the {@link GamePacketDecoder} class.
 */
public class TestGamePacketDecoder {

	/**
	 * The ISAAC seed shared by the simulated client and the decoder.
	 */
	private static final int[] SEED = { 1, 2, 3, 4 };

	/**
	 * The release whose packet table is used.
	 */
	private final Release release = new Release317();

	/**
	 * Finds an incoming opcode of the specified type and length.
	 * @param type The packet type.
	 * @param length The fixed length, or -1 for any.
	 * @return The opcode.
	 */
	private int findOpcode(PacketType type, int length) {
		return IntStream.range(0, 256).filter(opcode -> {
			PacketMetaData meta = release.getIncomingPacketMetaData(opcode);
			return meta != null && meta.getType() == type && (length < 0 || meta.getLength() == length);
		}).findFirst().orElseThrow();
	}

	/**
	 * Tests that zero-length, fixed and variable byte packets are decoded,
	 * including when their bytes arrive split across several reads.
	 */
	@Test
	public void testDecodeAcrossReads() {
		int empty = findOpcode(PacketType.FIXED, 0);
		int fixed = IntStream.range(0, 256).filter(opcode -> {
			PacketMetaData meta = release.getIncomingPacketMetaData(opcode);
			return meta != null && meta.getType() == PacketType.FIXED && meta.getLength() >= 2;
		}).findFirst().orElseThrow();
		int fixedLength = release.getIncomingPacketMetaData(fixed).getLength();
		int variable = findOpcode(PacketType.VARIABLE_BYTE, -1);

		IsaacRandom client = new IsaacRandom(SEED.clone());
		ByteBuf wire = Unpooled.buffer();
		wire.writeByte(empty + client.nextInt());
		wire.writeByte(fixed + client.nextInt());
		for (int i = 0; i < fixedLength; i++) {
			wire.writeByte(i);
		}
		wire.writeByte(variable + client.nextInt());
		wire.writeByte(3);
		wire.writeBytes(new byte[] { 7, 8, 9 });

		EmbeddedChannel channel = new EmbeddedChannel(new GamePacketDecoder(new IsaacRandom(SEED.clone()), release));
		// deliver one byte at a time to exercise every decoder state boundary
		while (wire.isReadable()) {
			channel.writeInbound(wire.readRetainedSlice(1));
		}
		wire.release();

		GamePacket packet = channel.readInbound();
		assertEquals(empty, packet.getOpcode());
		assertEquals(0, packet.getLength());
		packet.release();

		packet = channel.readInbound();
		assertEquals(fixed, packet.getOpcode());
		assertEquals(fixedLength, packet.getLength());
		assertEquals(1, packet.getPayload().getByte(1));
		packet.release();

		packet = channel.readInbound();
		assertEquals(variable, packet.getOpcode());
		assertEquals(3, packet.getLength());
		assertEquals(9, packet.getPayload().getByte(2));
		packet.release();

		assertNull(channel.readInbound());
		assertFalse(channel.finish());
	}

}
