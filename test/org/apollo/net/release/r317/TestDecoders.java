package org.apollo.net.release.r317;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

import org.apollo.game.event.impl.ChatEvent;
import org.apollo.game.event.impl.FifthItemActionEvent;
import org.apollo.game.event.impl.FirstObjectActionEvent;
import org.apollo.game.event.impl.ItemActionEvent;
import org.apollo.game.event.impl.MagicOnGroundItemEvent;
import org.apollo.game.event.impl.MagicOnItemEvent;
import org.apollo.game.event.impl.MagicOnObjectEvent;
import org.apollo.game.event.impl.MagicOnPlayerEvent;
import org.apollo.game.event.impl.SecondItemActionEvent;
import org.apollo.game.event.impl.SwitchItemEvent;
import org.apollo.game.event.impl.ThirdItemActionEvent;
import org.apollo.game.event.impl.ThirdObjectActionEvent;
import org.apollo.game.event.impl.WalkEvent;
import org.apollo.game.model.Position;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.meta.PacketType;
import org.apollo.util.TextUtil;
import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;

/**
 * Tests decoders against packets built byte for byte as the 317 and 377
 * clients write them (their {@code Buffer} write methods are mirrored below),
 * for the packets whose decoders once read a field with the wrong
 * transformation.
 */
public class TestDecoders {

	/**
	 * Writes a packet's payload the way the clients' {@code Buffer} does.
	 */
	private static final class ClientBuffer {

		/**
		 * The bytes written.
		 */
		private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

		/**
		 * Writes a byte.
		 * @param value The value.
		 * @return This buffer.
		 */
		ClientBuffer p1(int value) {
			bytes.write(value);
			return this;
		}

		/**
		 * Writes a big endian short (317 write16).
		 * @param value The value.
		 * @return This buffer.
		 */
		ClientBuffer p2(int value) {
			return p1(value >> 8).p1(value);
		}

		/**
		 * Writes a big endian short, adding 128 to the low byte (317 write16A,
		 * 377 putOffsetShortBE).
		 * @param value The value.
		 * @return This buffer.
		 */
		ClientBuffer p2a(int value) {
			return p1(value >> 8).p1(value + 128);
		}

		/**
		 * Writes a little endian short (317 write16LE, 377 putShortLE).
		 * @param value The value.
		 * @return This buffer.
		 */
		ClientBuffer p2le(int value) {
			return p1(value).p1(value >> 8);
		}

		/**
		 * Writes a little endian short, adding 128 to the low byte (317
		 * write16LEA, 377 putOffsetShortLE).
		 * @param value The value.
		 * @return This buffer.
		 */
		ClientBuffer p2lea(int value) {
			return p1(value + 128).p1(value >> 8);
		}

		/**
		 * Writes a negated byte (317 write8C).
		 * @param value The value.
		 * @return This buffer.
		 */
		ClientBuffer p1c(int value) {
			return p1(-value);
		}

		/**
		 * Writes a byte subtracted from 128 (317 write8S).
		 * @param value The value.
		 * @return This buffer.
		 */
		ClientBuffer p1s(int value) {
			return p1(128 - value);
		}

		/**
		 * Writes bytes in reverse, adding 128 to each (317 writeA).
		 * @param data The bytes.
		 * @return This buffer.
		 */
		ClientBuffer bytesReversedA(byte[] data) {
			for (int i = data.length - 1; i >= 0; i--) {
				p1(data[i] + 128);
			}
			return this;
		}

		/**
		 * Makes a packet of the bytes written.
		 * @param opcode The opcode.
		 * @return The packet.
		 */
		GamePacket packet(int opcode) {
			return new GamePacket(opcode, PacketType.FIXED, Unpooled.wrappedBuffer(bytes.toByteArray()));
		}

	}

	/**
	 * Checks an item action event's fields.
	 * @param event The event.
	 * @param interfaceId The expected interface id.
	 * @param id The expected item id.
	 * @param slot The expected slot.
	 */
	private static void assertItemAction(ItemActionEvent event, int interfaceId, int id, int slot) {
		assertEquals(interfaceId, event.getInterfaceId(), "interface");
		assertEquals(id, event.getId(), "item");
		assertEquals(slot, event.getSlot(), "slot");
	}

	/**
	 * Tests the chat packet (4): the client writes the effects and colour
	 * subtracted from 128, then the compressed text reversed, plus 128.
	 */
	@Test
	public void testChat() {
		byte[] text = new byte[100];
		int length = TextUtil.compress("hello world", text);
		GamePacket packet = new ClientBuffer().p1s(2).p1s(9).bytesReversedA(Arrays.copyOf(text, length)).packet(4);
		ChatEvent event = new ChatEventDecoder().decode(packet);
		assertEquals(2, event.getTextEffects());
		assertEquals(9, event.getTextColor());
		assertEquals("Hello world", event.getMessage());
	}

	/**
	 * Tests the move item packet (214): the destination slot is a plain
	 * little endian short.
	 */
	@Test
	public void testSwitchItem() {
		GamePacket packet = new ClientBuffer().p2lea(3214).p1c(0).p2lea(5).p2le(27).packet(214);
		SwitchItemEvent event = new SwitchItemEventDecoder().decode(packet);
		assertEquals(3214, event.getInterfaceId());
		assertFalse(event.isInserting());
		assertEquals(5, event.getOldSlot());
		assertEquals(27, event.getNewSlot());
	}

	/**
	 * Tests the item option packets whose slot or interface is a plain
	 * little endian short: 117 (the bank's "Withdraw 5"), 43 ("Withdraw 10")
	 * and 135 ("Withdraw X").
	 */
	@Test
	public void testItemActions() {
		SecondItemActionEvent second = new SecondItemActionEventDecoder()
				.decode(new ClientBuffer().p2lea(5382).p2lea(4151).p2le(0).packet(117));
		assertItemAction(second, 5382, 4151, 0);

		ThirdItemActionEvent third = new ThirdItemActionEventDecoder()
				.decode(new ClientBuffer().p2le(5382).p2a(1215).p2a(300).packet(43));
		assertItemAction(third, 5382, 1215, 300);

		FifthItemActionEvent fifth = new FifthItemActionEventDecoder()
				.decode(new ClientBuffer().p2le(12).p2a(5064).p2le(995).packet(135));
		assertItemAction(fifth, 5064, 995, 12);
	}

	/**
	 * Tests the first object option packet (132): x, then the object id, then
	 * y. Read as x, y, id, no object was ever found.
	 */
	@Test
	public void testFirstObjectAction() {
		GamePacket packet = new ClientBuffer().p2lea(3098).p2(9398).p2a(3496).packet(132);
		FirstObjectActionEvent event = new FirstObjectActionEventDecoder().decode(packet);
		assertEquals(9398, event.getId());
		assertEquals(new Position(3098, 3496), event.getPosition());
	}

	/**
	 * Tests the 377 client's third object option (50): y, then the object id,
	 * then x.
	 */
	@Test
	public void testThirdObjectAction377() {
		GamePacket packet = new ClientBuffer().p2a(3222).p2le(2213).p2lea(3254).packet(50);
		ThirdObjectActionEvent event = new org.apollo.net.release.r377.ThirdObjectActionEventDecoder().decode(packet);
		assertEquals(2213, event.getId());
		assertEquals(3254, event.getPosition().getX());
		assertEquals(3222, event.getPosition().getY());
	}

	/**
	 * Tests the magic on player packet (249): the player's index with 128
	 * added to its low byte, then the spell's button little endian, as the
	 * client's castSpellOnPlayer writes them.
	 */
	@Test
	public void testMagicOnPlayer() {
		GamePacket packet = new ClientBuffer().p2a(1234).p2le(12891).packet(249);
		MagicOnPlayerEvent event = new MagicOnPlayerEventDecoder().decode(packet);
		assertEquals(1234, event.getIndex());
		assertEquals(12891, event.getSpellId());
	}

	/**
	 * Tests a spell cast on an item (237), an item on the ground (181) and an
	 * object (35), as the client's useSpellOnItem, castSpellOnGroundObj and
	 * castSpellOnLoc write them.
	 */
	@Test
	public void testMagicOnThings() {
		MagicOnItemEvent item = new MagicOnItemEventDecoder()
				.decode(new ClientBuffer().p2(27).p2a(4151).p2(3214).p2a(1178).packet(237));
		assertEquals(27, item.getSlot());
		assertEquals(4151, item.getId());
		assertEquals(3214, item.getInterfaceId());
		assertEquals(1178, item.getSpellId());

		MagicOnGroundItemEvent ground = new MagicOnGroundItemEventDecoder()
				.decode(new ClientBuffer().p2le(3473).p2(245).p2le(2933).p2a(1168).packet(181));
		assertEquals(245, ground.getId());
		assertEquals(2933, ground.getX());
		assertEquals(3473, ground.getY());
		assertEquals(1168, ground.getSpellId());

		MagicOnObjectEvent object = new MagicOnObjectEventDecoder()
				.decode(new ClientBuffer().p2le(3088).p2a(1186).p2a(3569).p2le(2152).packet(35));
		assertEquals(2152, object.getId());
		assertEquals(3088, object.getX());
		assertEquals(3569, object.getY());
		assertEquals(1186, object.getSpellId());
	}

	/**
	 * Tests packet lengths that were once wrong: the 317 client sends 8
	 * bytes for using an item on an NPC (57) and for a name entered in the
	 * chat box (60), and the 377 client's private message (227) is
	 * variable-length. A wrong length scrambles every packet after it.
	 */
	@Test
	public void testPacketLengths() {
		assertEquals(8, Release317.PACKET_LENGTHS[57]);
		assertEquals(8, Release317.PACKET_LENGTHS[60]);
		assertEquals(-1, org.apollo.net.release.r377.Release377.PACKET_LENGTHS[227]);
		// the 317 decoders' packets, as the client writes them
		int[][] sizes = { { 4, -1 }, { 101, 13 }, { 164, -1 }, { 248, -1 }, { 98, -1 }, { 185, 2 }, { 128, 2 },
			{ 153, 2 }, { 73, 2 }, { 139, 2 }, { 39, 2 }, { 103, -1 }, { 214, 7 }, { 132, 6 }, { 252, 6 },
			{ 70, 6 }, { 41, 6 }, { 145, 6 }, { 117, 6 }, { 43, 6 }, { 129, 6 }, { 135, 6 }, { 130, 0 },
			{ 208, 4 }, { 249, 4 }, { 237, 8 }, { 181, 8 }, { 35, 8 }, { 0, 0 } };
		for (int[] size : sizes) {
			assertEquals(size[1], Release317.PACKET_LENGTHS[size[0]], "length of packet " + size[0]);
		}
	}

	/**
	 * Tests the walk packets: the first tile, the turns as offsets from it,
	 * and whether ctrl was held. A walk by the minimap (248) has 14 bytes
	 * more at its end.
	 */
	@Test
	public void testWalk() {
		for (int opcode : new int[] { 164, 98, 248 }) {
			ClientBuffer buffer = new ClientBuffer();
			buffer.p2lea(3222).p1(-3).p1(2).p1(4).p1(-5).p2le(3218).p1c(1);
			for (int i = 0; opcode == 248 && i < 14; i++) {
				buffer.p1(99);
			}
			WalkEvent event = new WalkEventDecoder().decode(buffer.packet(opcode));
			assertArrayEquals(new Position[] { new Position(3222, 3218), new Position(3219, 3220), new Position(3226, 3213) },
					event.getSteps(), "opcode " + opcode);
			assertTrue(event.isRunning());
		}
	}

}
