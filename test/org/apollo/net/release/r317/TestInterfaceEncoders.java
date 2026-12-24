package org.apollo.net.release.r317;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;

import org.apollo.game.event.impl.ConfigEvent;
import org.apollo.game.event.impl.MultiCombatEvent;
import org.apollo.game.event.impl.OpenDialogueEvent;
import org.apollo.game.event.impl.OpenOverlayEvent;
import org.apollo.game.event.impl.SelectTabEvent;
import org.apollo.game.event.impl.SetInterfaceHiddenEvent;
import org.apollo.game.event.impl.SetInterfaceItemModelEvent;
import org.apollo.game.event.impl.SetInterfaceTextEvent;
import org.apollo.game.event.impl.UpdateRunEnergyEvent;
import org.apollo.game.event.impl.UpdateSlottedItemsEvent;
import org.apollo.game.event.impl.UpdateWeightEvent;
import org.apollo.game.model.Item;
import org.apollo.game.model.SlottedItem;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.meta.PacketType;
import org.junit.jupiter.api.Test;

/**
 * Tests the 317 encoders the combat interfaces and the player controls tab
 * use, byte for byte against how the 317 client reads each packet.
 */
public class TestInterfaceEncoders {

	/**
	 * Gets a packet's payload and releases the packet.
	 * @param packet The packet.
	 * @return The payload's bytes.
	 */
	private static byte[] payload(GamePacket packet) {
		byte[] bytes = new byte[packet.getPayload().readableBytes()];
		packet.getPayload().readBytes(bytes);
		packet.release();
		return bytes;
	}

	/**
	 * Tests the config packets: 36 for a byte value, 87 for a larger one.
	 */
	@Test
	public void testConfig() {
		GamePacket small = new ConfigEventEncoder().encode(new ConfigEvent(43, 2));
		assertEquals(36, small.getOpcode());
		// the client reads an unsigned little endian short, then a signed byte
		assertArrayEquals(new byte[] { 43, 0, 2 }, payload(small));

		GamePacket large = new ConfigEventEncoder().encode(new ConfigEvent(300, 1000));
		assertEquals(87, large.getOpcode());
		byte[] bytes = payload(large);
		assertEquals(6, bytes.length);
		assertEquals(300, (bytes[0] & 0xFF) | (bytes[1] & 0xFF) << 8);
		// the client reads the int as ((b2 << 24) + (b3 << 16) + (b0 << 8) + b1)
		int value = (bytes[4] & 0xFF) << 24 | (bytes[5] & 0xFF) << 16 | (bytes[2] & 0xFF) << 8 | bytes[3] & 0xFF;
		assertEquals(1000, value);

		GamePacket negative = new ConfigEventEncoder().encode(new ConfigEvent(7, -1));
		assertEquals(36, negative.getOpcode());
		assertArrayEquals(new byte[] { 7, 0, -1 }, payload(negative));
	}

	/**
	 * Tests the interface text packet (126): the text, then the id plus 128 in
	 * its low byte.
	 */
	@Test
	public void testText() {
		GamePacket packet = new SetInterfaceTextEventEncoder().encode(new SetInterfaceTextEvent(1675, "Stab: +7"));
		assertEquals(126, packet.getOpcode());
		assertEquals(PacketType.VARIABLE_SHORT, packet.getType());
		byte[] bytes = payload(packet);
		assertEquals("Stab: +7", new String(bytes, 0, 8, StandardCharsets.US_ASCII));
		assertEquals(10, bytes[8]);
		int id = (bytes[9] & 0xFF) << 8 | (bytes[10] - 128) & 0xFF;
		assertEquals(1675, id);
	}

	/**
	 * Tests the hide layer packet (171): a flag, then the id.
	 */
	@Test
	public void testHidden() {
		GamePacket packet = new SetInterfaceHiddenEventEncoder().encode(new SetInterfaceHiddenEvent(7599, false));
		assertEquals(171, packet.getOpcode());
		assertArrayEquals(new byte[] { 0, 0x1D, (byte) 0xAF }, payload(packet));
	}

	/**
	 * Tests the interface item model packet (246): the id little endian, then
	 * the zoom and the item.
	 */
	@Test
	public void testItemModel() {
		GamePacket packet = new SetInterfaceItemModelEventEncoder()
				.encode(new SetInterfaceItemModelEvent(2424, 4587, 200));
		assertEquals(246, packet.getOpcode());
		assertArrayEquals(new byte[] { 0x78, 0x09, 0, (byte) 200, 0x11, (byte) 0xEB }, payload(packet));
	}

	/**
	 * Tests the run energy packet (110): an unsigned byte of percent.
	 */
	@Test
	public void testRunEnergy() {
		GamePacket packet = new UpdateRunEnergyEventEncoder().encode(new UpdateRunEnergyEvent(100));
		assertEquals(110, packet.getOpcode());
		assertEquals(PacketType.FIXED, packet.getType());
		assertArrayEquals(new byte[] { 100 }, payload(packet));
	}

	/**
	 * Tests the multi-way combat packet (61): a byte the client compares
	 * with 1.
	 */
	@Test
	public void testMultiCombat() {
		GamePacket packet = new MultiCombatEventEncoder().encode(new MultiCombatEvent(true));
		assertEquals(61, packet.getOpcode());
		assertEquals(PacketType.FIXED, packet.getType());
		assertArrayEquals(new byte[] { 1 }, payload(packet));
		assertArrayEquals(new byte[] { 0 }, payload(new MultiCombatEventEncoder().encode(new MultiCombatEvent(false))));
	}

	/**
	 * Tests the overlay packet (208): a signed little endian short.
	 */
	@Test
	public void testOverlay() {
		GamePacket packet = new OpenOverlayEventEncoder().encode(new OpenOverlayEvent(12000));
		assertEquals(208, packet.getOpcode());
		assertEquals(PacketType.FIXED, packet.getType());
		assertArrayEquals(new byte[] { (byte) (12000 & 0xFF), 12000 >> 8 }, payload(packet));
		assertArrayEquals(new byte[] { -1, -1 },
				payload(new OpenOverlayEventEncoder().encode(new OpenOverlayEvent(OpenOverlayEvent.NONE))));
	}

	/**
	 * Tests the dialogue packet (164): an unsigned little endian short.
	 */
	@Test
	public void testDialogue() {
		GamePacket packet = new OpenDialogueEventEncoder().encode(new OpenDialogueEvent(2469));
		assertEquals(164, packet.getOpcode());
		assertEquals(PacketType.FIXED, packet.getType());
		assertArrayEquals(new byte[] { (byte) (2469 & 0xFF), 2469 >> 8 }, payload(packet));
	}

	/**
	 * Tests the select tab packet (106): the client negates the byte.
	 */
	@Test
	public void testSelectTab() {
		GamePacket packet = new SelectTabEventEncoder().encode(new SelectTabEvent(6));
		assertEquals(106, packet.getOpcode());
		assertEquals(PacketType.FIXED, packet.getType());
		assertArrayEquals(new byte[] { -6 }, payload(packet));
	}

	/**
	 * Tests the weight packet (240): a signed big endian short of kilograms.
	 */
	@Test
	public void testWeight() {
		GamePacket packet = new UpdateWeightEventEncoder().encode(new UpdateWeightEvent(300));
		assertEquals(240, packet.getOpcode());
		assertArrayEquals(new byte[] { 1, 44 }, payload(packet));
		assertArrayEquals(new byte[] { -1, -4 }, payload(new UpdateWeightEventEncoder().encode(new UpdateWeightEvent(-4))));
	}

	/**
	 * Tests the slot update packet (34): slots up to 127 take one byte, those
	 * from 128 on two, with the top bit set.
	 */
	@Test
	public void testSlottedItems() {
		GamePacket packet = new UpdateSlottedItemsEventEncoder().encode(new UpdateSlottedItemsEvent(5382,
				new SlottedItem(127, new Item(995, 3)), new SlottedItem(128, new Item(995, 3)), new SlottedItem(351, null)));
		assertEquals(34, packet.getOpcode());
		assertArrayEquals(new byte[] {
			0x15, 0x06, // interface 5382
			127, 0x03, (byte) 0xE4, 3, // item 995 is sent as 996
			(byte) 0x80, (byte) 0x80, 0x03, (byte) 0xE4, 3,
			(byte) 0x81, 0x5F, 0, 0, 0, // slot 351, now empty
		}, payload(packet));
	}

}
