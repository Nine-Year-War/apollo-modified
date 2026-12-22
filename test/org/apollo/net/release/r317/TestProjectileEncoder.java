package org.apollo.net.release.r317;

import static org.junit.jupiter.api.Assertions.*;

import org.apollo.game.event.impl.ProjectileEvent;
import org.apollo.game.event.impl.TileGraphicEvent;
import org.apollo.game.model.Graphic;
import org.apollo.game.model.Player;
import org.apollo.game.model.Position;
import org.apollo.game.model.Projectile;
import org.apollo.net.codec.game.GamePacket;
import org.apollo.net.meta.PacketType;
import org.apollo.security.PlayerCredentials;
import org.junit.jupiter.api.Test;

/**
 * Tests the projectile packet and the head icon byte against how the 317
 * client reads them ({@code readZoneUpdate}, {@code readMapProjectile} and
 * {@code PlayerEntity.read}).
 */
public class TestProjectileEncoder {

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
	 * Tests a projectile at a player, read back as the client reads it: the
	 * zone base (y plain, x negated), the tile in the zone, the offset to the
	 * destination, the target, the graphic, heights and cycles.
	 */
	@Test
	public void testProjectile() {
		Position region = new Position(3222, 3222);
		Position source = new Position(3220, 3219);
		Position destination = new Position(3215, 3225);
		Player target = new Player(new PlayerCredentials("target", "pw", 0, 0), destination);
		target.setIndex(7);
		Projectile projectile = new Projectile(source, destination, target, 10, 43, 31, 41, 76, 15, 11);

		GamePacket packet = new ProjectileEventEncoder().encode(new ProjectileEvent(region, projectile));
		assertEquals(60, packet.getOpcode());
		assertEquals(PacketType.VARIABLE_SHORT, packet.getType());
		byte[] bytes = payload(packet);
		assertEquals(18, bytes.length);

		int localX = source.getLocalX(region);
		int localY = source.getLocalY(region);
		int baseY = bytes[0] & 0xFF;
		int baseX = -bytes[1] & 0xFF;
		assertEquals(localY & ~7, baseY);
		assertEquals(localX & ~7, baseX);
		assertEquals(117, bytes[2] & 0xFF);

		int position = bytes[3] & 0xFF;
		int srcX = baseX + (position >> 4 & 7);
		int srcY = baseY + (position & 7);
		assertEquals(localX, srcX);
		assertEquals(localY, srcY);
		assertEquals(destination.getLocalX(region), srcX + bytes[4], "signed x offset");
		assertEquals(destination.getLocalY(region), srcY + bytes[5], "signed y offset");
		assertEquals(-8, (short) ((bytes[6] & 0xFF) << 8 | bytes[7] & 0xFF), "player 7 is -(7 + 1)");
		assertEquals(10, (bytes[8] & 0xFF) << 8 | bytes[9] & 0xFF);
		assertEquals(43, bytes[10] & 0xFF);
		assertEquals(31, bytes[11] & 0xFF);
		assertEquals(41, (bytes[12] & 0xFF) << 8 | bytes[13] & 0xFF);
		assertEquals(76, (bytes[14] & 0xFF) << 8 | bytes[15] & 0xFF);
		assertEquals(15, bytes[16] & 0xFF);
		assertEquals(11, bytes[17] & 0xFF);
	}

	/**
	 * Tests a graphic on a tile, read back as the client's readMapAnim does:
	 * the zone base, then zone packet 4 with the tile in the zone, the graphic,
	 * its height and its delay.
	 */
	@Test
	public void testTileGraphic() {
		Position region = new Position(3222, 3222), tile = new Position(3215, 3229);
		GamePacket packet = new TileGraphicEventEncoder().encode(new TileGraphicEvent(region, tile, new Graphic(144, 300, 20)));
		assertEquals(60, packet.getOpcode());
		assertEquals(PacketType.VARIABLE_SHORT, packet.getType());
		byte[] bytes = payload(packet);
		assertEquals(9, bytes.length);
		assertEquals(4, bytes[2]);
		assertEquals(tile.getLocalX(region), (-bytes[1] & 0xFF) + (bytes[3] >> 4 & 7));
		assertEquals(tile.getLocalY(region), (bytes[0] & 0xFF) + (bytes[3] & 7));
		assertEquals(144, (bytes[4] & 0xFF) << 8 | bytes[5] & 0xFF);
		assertEquals(20, bytes[6] & 0xFF);
		assertEquals(300, (bytes[7] & 0xFF) << 8 | bytes[8] & 0xFF);
	}

	/**
	 * Tests the head icon bits: the client draws a player's head icon slot n
	 * for bit n: 3 to 5 for the protection prayers, 6, 1 and 2 for
	 * Retribution, Smite and Redemption (the client's player table).
	 */
	@Test
	public void testHeadIcons() {
		assertEquals(0, PlayerSynchronizationEventEncoder.headIcons(Player.NO_PRAYER_ICON, false));
		assertEquals(8, PlayerSynchronizationEventEncoder.headIcons(0, false));
		assertEquals(16, PlayerSynchronizationEventEncoder.headIcons(1, false));
		assertEquals(32, PlayerSynchronizationEventEncoder.headIcons(2, false));
		// the client's player table holds these on the bits players never use
		assertEquals(64, PlayerSynchronizationEventEncoder.headIcons(3, false), "Retribution");
		assertEquals(2, PlayerSynchronizationEventEncoder.headIcons(4, false), "Smite");
		assertEquals(4, PlayerSynchronizationEventEncoder.headIcons(5, false), "Redemption");
		assertEquals(0, PlayerSynchronizationEventEncoder.headIcons(6, false));
		assertEquals(1, PlayerSynchronizationEventEncoder.headIcons(Player.NO_PRAYER_ICON, true), "a skull");
		assertEquals(1 | 32, PlayerSynchronizationEventEncoder.headIcons(2, true), "a skull and a prayer");
	}

}
