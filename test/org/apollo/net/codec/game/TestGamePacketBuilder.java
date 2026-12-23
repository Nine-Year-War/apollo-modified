package org.apollo.net.codec.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;

/**
 * A test for the bit access mode of the {@link GamePacketBuilder}.
 */
public class TestGamePacketBuilder {

	/**
	 * Tests that bits are packed most-significant first across byte
	 * boundaries, and that byte access resumes on the next whole byte.
	 */
	@Test
	public void testBitAccess() {
		GamePacketBuilder builder = new GamePacketBuilder(1);
		builder.put(DataType.BYTE, 0x7F);

		builder.switchToBitAccess();
		builder.putBits(1, 1);
		builder.putBits(2, 0);
		builder.putBits(5, 0b10101); // first bit byte: 1 00 10101 = 0x95
		builder.putBits(4, 0xF); // second bit byte: 1111 0000 = 0xF0
		builder.switchToByteAccess();

		builder.put(DataType.BYTE, 0x01);

		GamePacket packet = builder.toGamePacket();
		ByteBuf payload = packet.getPayload();
		assertEquals(4, packet.getLength());
		assertEquals(0x7F, payload.getUnsignedByte(0));
		assertEquals(0x95, payload.getUnsignedByte(1));
		assertEquals(0xF0, payload.getUnsignedByte(2));
		assertEquals(0x01, payload.getUnsignedByte(3));
		packet.release();
	}

	/**
	 * Tests a long run of bits which grows the buffer several times: every
	 * bit not explicitly written must read as zero.
	 */
	@Test
	public void testBitAccessGrowsZeroed() {
		GamePacketBuilder builder = new GamePacketBuilder(1);
		builder.switchToBitAccess();
		for (int i = 0; i < 2000; i++) {
			builder.putBits(1, 1);
			builder.putBits(7, 0);
		}
		builder.switchToByteAccess();

		GamePacket packet = builder.toGamePacket();
		assertEquals(2000, packet.getLength());
		for (int i = 0; i < 2000; i++) {
			assertEquals(0x80, packet.getPayload().getUnsignedByte(i), "byte " + i);
		}
		packet.release();
	}

	/**
	 * Tests that smarts are read back as they were written: one byte up to
	 * 127, and from 128 on two, with the top bit set.
	 */
	@Test
	public void testSmarts() {
		int[] values = { 0, 1, 127, 128, 255, 256, 351, 16384, 32767 };
		for (int value : values) {
			GamePacketBuilder builder = new GamePacketBuilder(1);
			builder.putSmart(value);
			GamePacket packet = builder.toGamePacket();
			assertEquals(value < 128 ? 1 : 2, packet.getLength(), "length of " + value);
			assertEquals(value >= 128, packet.getPayload().getByte(0) < 0, "top bit of " + value);
			assertEquals(value, new GamePacketReader(packet).getUnsignedSmart());
			packet.release();
		}
	}

	/**
	 * Tests that a signed smart is an unsigned one, less 64 in one byte and
	 * less 16384 in two, as the client writes and reads them.
	 */
	@Test
	public void testSignedSmarts() {
		int[][] smarts = { { 0, -64 }, { 64, 0 }, { 127, 63 }, { 128, 128 - 16384 }, { 16384, 0 }, { 32767, 16383 } };
		for (int[] smart : smarts) {
			GamePacketBuilder builder = new GamePacketBuilder(1);
			builder.putSmart(smart[0]);
			GamePacket packet = builder.toGamePacket();
			assertEquals(smart[1], new GamePacketReader(packet).getSignedSmart());
			packet.release();
		}
	}

}
