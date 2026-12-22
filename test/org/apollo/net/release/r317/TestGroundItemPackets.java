package org.apollo.net.release.r317;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.apollo.game.event.impl.ClearRegionEvent;
import org.apollo.game.event.impl.ItemOptionEvent;
import org.apollo.game.event.impl.PickupItemEvent;
import org.apollo.game.event.impl.RegionUpdateEvent;
import org.apollo.game.event.impl.RegionUpdateEvent.AddGroundItem;
import org.apollo.game.event.impl.RegionUpdateEvent.RemoveGroundItem;
import org.apollo.game.event.impl.RegionUpdateEvent.UpdateGroundItem;
import org.apollo.game.model.Position;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.meta.PacketType;
import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;

/**
 * Tests the ground item packets byte for byte against the 317 client: the
 * region update (60) and clear (64) packets the server sends, read back with
 * the client's own reads; and the item option (122, 16, 75, 87) and take
 * (236) packets the client sends, written with its own writes.
 */
public class TestGroundItemPackets {

	/**
	 * Reads a payload as the client's {@code Buffer} does.
	 */
	private static final class ClientReader {

		/**
		 * The bytes.
		 */
		private final byte[] data;

		/**
		 * The position.
		 */
		private int position;

		/**
		 * Reads a packet's payload, releasing it.
		 * @param packet The packet.
		 */
		ClientReader(GamePacket packet) {
			data = new byte[packet.getPayload().readableBytes()];
			packet.getPayload().readBytes(data);
			packet.release();
		}

		int u8() {
			return data[position++] & 0xff;
		}

		int u8a() {
			return data[position++] - 128 & 0xff;
		}

		int u8c() {
			return -data[position++] & 0xff;
		}

		int u8s() {
			return 128 - data[position++] & 0xff;
		}

		int u16() {
			position += 2;
			return ((data[position - 2] & 0xff) << 8) + (data[position - 1] & 0xff);
		}

		int u16lea() {
			position += 2;
			return ((data[position - 1] & 0xff) << 8) + (data[position - 2] - 128 & 0xff);
		}

		boolean done() {
			return position == data.length;
		}

	}

	/**
	 * The position a client's map is built around, and a region in it.
	 */
	private static final Position BASE = new Position(3222, 3222), REGION = new Position(3224, 3216);

	/**
	 * Tests a region update read as the client reads it: the zone's local y
	 * then x negated, and each operation, with an amount past what the
	 * client can show sent as the most it can.
	 */
	@Test
	public void testRegionUpdate() {
		RegionUpdateEvent event = new RegionUpdateEvent(BASE, REGION, List.of(new AddGroundItem(995, 100_000, 3225, 3219),
				new RemoveGroundItem(4151, 3231, 3216), new UpdateGroundItem(882, 3224, 3223, 10, 15)));
		GamePacket packet = new RegionUpdateEventEncoder().encode(event);
		assertEquals(60, packet.getOpcode());
		assertEquals(PacketType.VARIABLE_SHORT, packet.getType());

		ClientReader in = new ClientReader(packet);
		// the map starts at region (402 - 6) * 8 = 3168 on both axes
		assertEquals(3216 - 3168, in.u8(), "zone y");
		assertEquals(3224 - 3168, in.u8c(), "zone x");

		assertEquals(44, in.u8());
		assertEquals(995, in.u16lea());
		assertEquals(0xFFFF, in.u16(), "the most the client can show");
		assertEquals(1 << 4 | 3, in.u8(), "x 1, y 3 in the zone");

		assertEquals(156, in.u8());
		assertEquals(7 << 4, in.u8a());
		assertEquals(4151, in.u16());

		assertEquals(84, in.u8());
		assertEquals(7, in.u8());
		assertEquals(882, in.u16());
		assertEquals(10, in.u16());
		assertEquals(15, in.u16());
		assertTrue(in.done());
	}

	/**
	 * Tests a region clear read as the client reads it: x negated, then y
	 * subtracted from 128.
	 */
	@Test
	public void testClearRegion() {
		GamePacket packet = new ClearRegionEventEncoder().encode(new ClearRegionEvent(BASE, REGION));
		assertEquals(64, packet.getOpcode());
		ClientReader in = new ClientReader(packet);
		assertEquals(3224 - 3168, in.u8c());
		assertEquals(3216 - 3168, in.u8s());
		assertTrue(in.done());
	}

	/**
	 * Writes bytes into a packet.
	 * @param opcode The opcode.
	 * @param bytes The bytes.
	 * @return The packet.
	 */
	private static GamePacket packet(int opcode, int... bytes) {
		byte[] payload = new byte[bytes.length];
		for (int i = 0; i < bytes.length; i++) {
			payload[i] = (byte) bytes[i];
		}
		return new GamePacket(opcode, PacketType.FIXED, Unpooled.wrappedBuffer(payload));
	}

	/**
	 * Tests the item option packets, written as the client's useObjOption
	 * methods write them (interface 3214, slot 5, item 526).
	 */
	@Test
	public void testItemOptions() {
		int iface = 3214, slot = 5, id = 526;
		// 122: write16LEA(interface), write16A(slot), write16LE(item)
		assertOption(1, new ItemOptionEventDecoder(1).decode(packet(122, iface + 128, iface >> 8, slot >> 8, slot + 128,
				id, id >> 8)));
		// 16: write16A(item), write16LEA(slot), write16LEA(interface)
		assertOption(3, new ItemOptionEventDecoder(3).decode(packet(16, id >> 8, id + 128, slot + 128, slot >> 8,
				iface + 128, iface >> 8)));
		// 75: write16LEA(interface), write16LE(slot), write16A(item)
		assertOption(4, new ItemOptionEventDecoder(4).decode(packet(75, iface + 128, iface >> 8, slot, slot >> 8, id >> 8,
				id + 128)));
		// 87: write16A(item), write16(interface), write16A(slot)
		assertOption(5, new ItemOptionEventDecoder(5).decode(packet(87, id >> 8, id + 128, iface >> 8, iface, slot >> 8,
				slot + 128)));
		assertThrows(IllegalArgumentException.class, () -> new ItemOptionEventDecoder(2), "option 2 is the equip packet");
	}

	/**
	 * Checks an item option event.
	 * @param option The option it should be.
	 * @param event The event.
	 */
	private static void assertOption(int option, ItemOptionEvent event) {
		assertEquals(option, event.getOption());
		assertEquals(3214, event.getInterfaceId());
		assertEquals(5, event.getSlot());
		assertEquals(526, event.getId());
	}

	/**
	 * Tests the take packet (236): write16LE(y), write16(item), write16LE(x).
	 */
	@Test
	public void testPickup() {
		int x = 3222, y = 3218, id = 995;
		PickupItemEvent event = new PickupItemEventDecoder().decode(packet(236, y, y >> 8, id >> 8, id, x, x >> 8));
		assertEquals(995, event.getId());
		assertEquals(3222, event.getX());
		assertEquals(3218, event.getY());
	}

	/**
	 * Tests the lengths the release expects for the packets the client
	 * sends.
	 */
	@Test
	public void testLengths() {
		for (int opcode : new int[] { 122, 16, 75, 87, 236 }) {
			assertEquals(6, Release317.PACKET_LENGTHS[opcode], "packet " + opcode);
		}
	}

}
